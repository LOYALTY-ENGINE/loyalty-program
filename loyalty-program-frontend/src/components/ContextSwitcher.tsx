"use client";

import { useEffect, useState } from "react";
import { Building2, Check, ChevronsUpDown, Loader2 } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { workContextApi, type WorkContext } from "@/lib/api";
import { getAccessToken, getAgencyId, getOrganizationId, saveSession } from "@/lib/session";
import { ssoLoginUrl } from "@/lib/sso";

/**
 * Organisation et agence de la session, et passage à une autre sans se reconnecter. Le
 * changement remplace les jetons : changer le seul en-tête X-Organization-Id garderait les
 * droits de l'ancienne organisation.
 *
 * Absent pour une session par clé API, liée à un seul tenant.
 */
export function ContextSwitcher() {
  const [contexts, setContexts] = useState<WorkContext[]>([]);
  const [failed, setFailed] = useState(false);
  const [switching, setSwitching] = useState(false);
  const t = useTranslations("ContextSwitcher");
  const locale = useLocale();

  useEffect(() => {
    if (!getAccessToken()) return;
    workContextApi
      .list()
      .then(setContexts)
      .catch(() => setFailed(true));
  }, []);

  if (failed) {
    // Liste indisponible : Yowyob One ID sait proposer le même choix.
    return (
      <Button variant="outline" size="sm" asChild>
        <a href={ssoLoginUrl("select_account")}>
          <Building2 className="w-4 h-4" />
          <span className="hidden sm:inline">{t("change")}</span>
        </a>
      </Button>
    );
  }
  if (contexts.length === 0) return null;

  const organizationId = getOrganizationId();
  const agencyId = getAgencyId();
  const current = contexts.find((c) => c.organizationId === organizationId);
  const currentAgency = current?.agencies.find((a) => a.agencyId === agencyId);
  const nameOf = (c: WorkContext) => c.organizationName ?? c.organizationCode ?? c.organizationId;
  const label = [current && nameOf(current), currentAgency?.name].filter(Boolean).join(" · ") || t("change");

  const switchTo = async (context: WorkContext, targetAgencyId: string | null) => {
    setSwitching(true);
    const target = { organizationId: context.organizationId, agencyId: targetAgencyId };
    try {
      const { mfaRequired, session } = await workContextApi.switchTo({ tenantId: context.tenantId, ...target });
      if (mfaRequired || !session) {
        window.location.assign(ssoLoginUrl("select_account", target));
        return;
      }
      saveSession({
        token: session.token,
        refreshToken: session.refreshToken,
        expiresInSeconds: session.expiresInSeconds,
        organizationId: session.organizationId,
        agencyId: session.agencyId,
      });
      // Rechargement complet : aucune donnée de l'ancienne organisation ne doit rester à l'écran.
      window.location.assign(`/${locale}/portal`);
    } catch (err) {
      toast.error(err instanceof Error ? err.message : t("failed"));
      setSwitching(false);
    }
  };

  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="outline" size="sm" disabled={switching} aria-label={`${t("change")} (${label})`}>
          {switching ? <Loader2 className="w-4 h-4 animate-spin" /> : <Building2 className="w-4 h-4" />}
          <span className="hidden sm:inline max-w-48 truncate">{label}</span>
          <ChevronsUpDown className="w-3.5 h-3.5 text-muted-foreground" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-72 max-h-96 overflow-y-auto">
        {contexts.map((context) => {
          const choices = [
            ...(context.organizationWide ? [{ id: null as string | null, name: t("wholeOrganization") }] : []),
            ...context.agencies.map((a) => ({ id: a.agencyId as string | null, name: a.name ?? a.code ?? a.agencyId })),
          ];
          return (
            <div key={`${context.tenantId}:${context.organizationId}`}>
              <DropdownMenuLabel className="truncate">{nameOf(context)}</DropdownMenuLabel>
              {context.eligible ? (
                choices.map((choice) => {
                  const active = context.organizationId === organizationId && choice.id === agencyId;
                  return (
                    <DropdownMenuItem
                      key={choice.id ?? "all"}
                      disabled={active}
                      onSelect={() => switchTo(context, choice.id)}
                    >
                      <Check className={`w-4 h-4 ${active ? "" : "invisible"}`} />
                      <span className="truncate">{choice.name}</span>
                    </DropdownMenuItem>
                  );
                })
              ) : (
                <p className="px-2 pb-2 text-xs text-muted-foreground">{context.reason ?? t("notEligible")}</p>
              )}
            </div>
          );
        })}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
