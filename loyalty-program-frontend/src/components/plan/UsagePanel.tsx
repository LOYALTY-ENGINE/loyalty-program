"use client";

import { Gauge } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { useUsage } from "@/hooks/useBackend";
import type { UsageCounter } from "@/lib/api";

const NEAR_LIMIT = 0.8;

/** Consommation de l'organisation, avec une jauge pour chaque compteur limité. */
export function UsagePanel() {
  const t = useTranslations("Usage");
  const locale = useLocale();
  const { data, isLoading, error } = useUsage();

  return (
    <section className="border border-border bg-card rounded-2xl shadow-sm overflow-hidden">
      <div className="bg-secondary px-6 py-4 border-b border-border flex flex-wrap items-center justify-between gap-2">
        <h2 className="flex items-center gap-2.5 font-semibold">
          <Gauge className="w-5 h-5 text-primary" aria-hidden />
          {t("title")}{data?.plan ? ` · ${data.plan}` : ""}
        </h2>
        {data && (
          <p className="text-xs text-muted-foreground">
            {t("until", { date: new Date(data.periodEnd).toLocaleDateString(locale) })}
          </p>
        )}
      </div>
      <div className="p-6">
        {isLoading ? (
          <div className="h-24 bg-muted rounded-lg animate-pulse" />
        ) : error || !data ? (
          <p className="text-sm text-muted-foreground">{t("error")}</p>
        ) : (
          <ul className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-x-8 gap-y-6">
            {data.counters.map(counter => <CounterItem key={counter.key} counter={counter} />)}
          </ul>
        )}
      </div>
    </section>
  );
}

function CounterItem({ counter }: { counter: UsageCounter }) {
  const t = useTranslations("Usage");
  const locale = useLocale();
  const { used, allowed, unit, onExceed } = counter;
  // next-intl lit le point comme un niveau d'imbrication.
  const messageKey = `counters.${counter.key.replaceAll(".", "_")}`;
  const label = t.has(messageKey) ? t(messageKey) : counter.label;

  if (unit === "boolean") {
    return (
      <li className="space-y-1.5 text-sm">
        <p>{label}</p>
        <p className="font-semibold">
          {allowed === 0 ? t("notIncluded") : used > 0 ? t("enabled") : t("disabled")}
        </p>
      </li>
    );
  }

  const reached = allowed !== null && used >= allowed;
  const near = allowed !== null && used >= allowed * NEAR_LIMIT;
  return (
    <li className="space-y-1.5 text-sm">
      <p>{label}</p>
      <p className="font-semibold tabular-nums">
        {used.toLocaleString(locale)}
        {allowed !== null && ` / ${allowed.toLocaleString(locale)}`}
      </p>
      {allowed !== null && (
        <div
          role="progressbar"
          aria-label={label}
          aria-valuemin={0}
          aria-valuemax={allowed}
          aria-valuenow={Math.min(used, allowed)}
          className="h-2 rounded-full bg-muted overflow-hidden"
        >
          <div
            className={`h-full rounded-full ${reached ? "bg-destructive" : near ? "bg-amber-500" : "bg-primary"}`}
            style={{ width: `${allowed === 0 ? 100 : Math.min(100, (used / allowed) * 100)}%` }}
          />
        </div>
      )}
      {reached && (
        <p className="text-xs text-muted-foreground">{onExceed === "warn" ? t("reachedWarn") : t("reachedBlock")}</p>
      )}
    </li>
  );
}
