"use client";

import { useEffect, useRef, useState } from "react";
import { Loader2, ShieldAlert } from "lucide-react";
import { useTranslations } from "next-intl";
import { Link, useRouter } from "@/i18n/routing";
import { AuthCard } from "@/components/AuthCard";
import { authApi } from "@/lib/api";
import { saveSession } from "@/lib/session";
import { ssoLoginUrl } from "@/lib/sso";

/**
 * Adresse de retour du SSO (YOWAUTH_REDIRECT_URI) : Yowyob One ID y renvoie le navigateur
 * avec ?code=…&state=…. Le code est remis au backend, qui vérifie le state contre le cookie
 * HttpOnly du parcours et l'échange au noyau avec la clé de l'application : ni la clé ni le
 * vérificateur PKCE n'atteignent le navigateur.
 */
export default function SsoCallbackPage() {
  const [failed, setFailed] = useState(false);
  // Le code ne sert qu'UNE fois : un seul échange, même si l'effet est rejoué (mode strict).
  const started = useRef(false);
  const router = useRouter();
  const t = useTranslations("Login");

  useEffect(() => {
    if (started.current) return;
    started.current = true;

    const params = new URLSearchParams(window.location.search);
    const code = params.get("code");
    const state = params.get("state");
    // Le code ne reste ni dans l'historique ni dans un signet.
    window.history.replaceState(null, "", window.location.pathname);

    if (!code || !state) {
      // Retour sans code (refus, erreur du portail) ou page rechargée après coup.
      // eslint-disable-next-line react-hooks/set-state-in-effect -- lecture unique de l'URL au montage
      setFailed(true);
      return;
    }

    authApi
      .completeSso({ code, state })
      .then((session) => {
        saveSession({
          token: session.token,
          refreshToken: session.refreshToken,
          expiresInSeconds: session.expiresInSeconds,
          organizationId: session.organizationId,
          agencyId: session.agencyId,
        });
        router.replace("/portal");
      })
      .catch(() => setFailed(true));
  }, [router]);

  if (!failed) {
    return (
      <AuthCard icon={<Loader2 className="w-8 h-8 text-primary animate-spin" />} title={t("callbackTitle")}>
        <p role="status" className="text-center text-sm text-muted-foreground">
          {t("callbackPending")}
        </p>
      </AuthCard>
    );
  }

  return (
    <AuthCard
      icon={<ShieldAlert className="w-8 h-8 text-primary" />}
      title={t("callbackFailedTitle")}
      error={t("callbackFailed")}
    >
      <div className="space-y-4">
        {/* Route serveur qui redirige vers Yowyob One ID : balise <a>, pas Link. */}
        <a
          href={ssoLoginUrl()}
          className="inline-flex items-center justify-center whitespace-nowrap rounded-lg text-sm font-medium transition-all shadow-md bg-primary text-primary-foreground hover:bg-primary/90 h-12 px-4 py-2 w-full active:scale-[0.98]"
        >
          {t("callbackRetry")}
        </a>
        <Link
          href="/login"
          className="block text-center text-xs text-muted-foreground hover:text-foreground transition-colors"
        >
          {t("loginTitle")}
        </Link>
      </div>
    </AuthCard>
  );
}
