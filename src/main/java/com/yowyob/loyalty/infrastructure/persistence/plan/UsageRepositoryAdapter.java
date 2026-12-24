package com.yowyob.loyalty.infrastructure.persistence.plan;

import com.yowyob.loyalty.domain.plan.model.PlanCounter;
import com.yowyob.loyalty.domain.plan.port.out.UsageRepository;
import com.yowyob.loyalty.domain.shared.model.TenantId;
import com.yowyob.loyalty.domain.shared.model.UserId;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Instant;

/**
 * Les compteurs d'objets sont relus dans les tables d'origine : ils ne peuvent pas dériver. Seuls
 * les événements, qui ne laissent pas toujours de trace, ont leur propre table.
 */
@Component
public class UsageRepositoryAdapter implements UsageRepository {

    private final DatabaseClient db;

    public UsageRepositoryAdapter(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Long> count(TenantId tenantId, PlanCounter counter, Instant periodStart) {
        String sql = switch (counter) {
            case MEMBERS -> "SELECT COUNT(*) FROM points_accounts WHERE tenant_id = :tenantId";
            case RULES -> "SELECT COUNT(*) FROM rules WHERE tenant_id = :tenantId AND status <> 'ARCHIVED'";
            case CAMPAIGNS -> "SELECT COUNT(*) FROM campaigns WHERE tenant_id = :tenantId "
                    + "AND status NOT IN ('COMPLETED', 'CANCELLED')";
            case PROMOS -> "SELECT COUNT(*) FROM promo_campaigns WHERE tenant_id = :tenantId AND active "
                    + "AND (end_date IS NULL OR end_date > NOW())";
            case REFERRAL -> "SELECT COUNT(*) FROM referral_programs WHERE tenant_id = :tenantId AND active";
            case EVENTS_PER_MONTH -> "SELECT COALESCE(SUM(used), 0)::BIGINT FROM plan_event_usage "
                    + "WHERE tenant_id = :tenantId AND hour >= :periodStart";
        };
        DatabaseClient.GenericExecuteSpec query = db.sql(sql).bind("tenantId", tenantId.value());
        if (counter.unit() == PlanCounter.Unit.RATE) {
            query = query.bind("periodStart", periodStart);
        }
        return query.map(row -> row.get(0, Long.class)).one();
    }

    @Override
    public Mono<Boolean> memberExists(TenantId tenantId, UserId memberId) {
        return db.sql("SELECT 1 FROM points_accounts WHERE tenant_id = :tenantId AND member_id = :memberId")
                .bind("tenantId", tenantId.value())
                .bind("memberId", memberId.value())
                .fetch().first().hasElement();
    }

    @Override
    public Mono<Void> recordEvent(TenantId tenantId) {
        return db.sql("""
                        INSERT INTO plan_event_usage (tenant_id, hour, used)
                        VALUES (:tenantId, date_trunc('hour', NOW()), 1)
                        ON CONFLICT (tenant_id, hour) DO UPDATE SET used = plan_event_usage.used + 1
                        """)
                .bind("tenantId", tenantId.value())
                .then();
    }

    @Override
    public Mono<Void> lock(TenantId tenantId, PlanCounter counter) {
        return db.sql("SELECT pg_advisory_xact_lock(hashtextextended(:name, 0))")
                .bind("name", tenantId.value() + ":" + counter.key())
                .then();
    }
}
