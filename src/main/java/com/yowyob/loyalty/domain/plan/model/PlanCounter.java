package com.yowyob.loyalty.domain.plan.model;

/**
 * Compteurs déclarés à la plateforme (docs/PLANS-LIMITES.md). Une clé publiée ne change plus :
 * les plans vendus s'y réfèrent. Tous se remplissent par organisation.
 */
public enum PlanCounter {

    MEMBERS("loyalty.members", "Membres du programme", Unit.COUNT, OnExceed.BLOCK),
    /** Signalé sans bloquer : refuser priverait de ses points un client en plein achat. */
    EVENTS_PER_MONTH("loyalty.events.per_month", "Événements traités par mois", Unit.RATE, OnExceed.WARN),
    RULES("loyalty.rules", "Règles de fidélité", Unit.COUNT, OnExceed.BLOCK),
    CAMPAIGNS("loyalty.campaigns", "Campagnes en cours ou programmées", Unit.COUNT, OnExceed.BLOCK),
    PROMOS("loyalty.promos", "Offres promo actives", Unit.COUNT, OnExceed.BLOCK),
    REFERRAL("loyalty.referral", "Parrainage", Unit.BOOLEAN, OnExceed.BLOCK);

    public enum Unit { COUNT, RATE, BOOLEAN }

    public enum OnExceed { BLOCK, WARN }

    private final String key;
    private final String label;
    private final Unit unit;
    private final OnExceed onExceed;

    PlanCounter(String key, String label, Unit unit, OnExceed onExceed) {
        this.key = key;
        this.label = label;
        this.unit = unit;
        this.onExceed = onExceed;
    }

    public String key() { return key; }
    public String label() { return label; }
    public Unit unit() { return unit; }
    public OnExceed onExceed() { return onExceed; }
}
