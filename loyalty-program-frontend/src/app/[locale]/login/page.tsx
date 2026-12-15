"use client";

import { useEffect, useState } from "react";
import { useRouter } from "@/i18n/routing";
import { Gift, AlertTriangle, Cpu, Key, Eye, EyeOff, Clock, LogIn } from "lucide-react";
import { useTranslations } from "next-intl";
import { LandingHeader } from "@/components/LandingHeader";
import { saveApiKey, setRemember } from "@/lib/session";
import { ssoLoginUrl } from "@/lib/sso";

/**
 * Connexion au portail. Les administrateurs se connectent par Yowyob One ID (SSO) : mot de
 * passe, MFA, inscription et choix de l'organisation se font sur le portail Yowyob, qui
 * ramène la personne sur /auth/callback. Seul l'accès développeur par clé API reste local.
 */
export default function AdminLoginPage() {
  const [mode, setMode] = useState<"sso" | "apiKey">("sso");
  const [apiKey, setApiKey] = useState("");
  const [showApiKey, setShowApiKey] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // « Se souvenir de moi » : la session survit à la fermeture de l'onglet (localStorage) au
  // lieu de mourir avec lui. Le choix est enregistré avant de partir vers Yowyob One ID :
  // la page de retour écrira les jetons à l'endroit choisi.
  const [remember, setRememberMe] = useState(false);
  // Arrivée depuis une session expirée : l'expliquer, sinon la déconnexion paraît arbitraire.
  const [sessionExpired, setSessionExpired] = useState(false);

  const router = useRouter();
  const t = useTranslations("Login");

  useEffect(() => {
    // Lu depuis window plutôt que via useSearchParams, qui imposerait une frontière Suspense
    // au prérendu de cette page.
    const params = new URLSearchParams(window.location.search);
    if (params.get("expired") === "1") {
      // eslint-disable-next-line react-hooks/set-state-in-effect -- lecture unique de l'URL au montage
      setSessionExpired(true);
      setError(t("sessionExpired"));
    } else if (params.get("error") === "sso-unavailable") {
      setError(t("ssoUnavailable"));
    }
  }, [t]);

  // Onboarding développeur : la clé API du tenant vaut authentification côté
  // backend, elle débloque directement le portail.
  const handleApiKeyLogin = (e: React.FormEvent) => {
    e.preventDefault();
    if (!apiKey.trim()) return;
    setRemember(remember);
    saveApiKey(apiKey.trim());
    router.push("/portal");
  };

  const rememberChoice = (
    <label className="flex items-center gap-2 px-1 text-xs text-muted-foreground cursor-pointer select-none">
      <input
        type="checkbox"
        checked={remember}
        onChange={(e) => setRememberMe(e.target.checked)}
        className="h-3.5 w-3.5 rounded border-border accent-primary"
      />
      {t("rememberMe")}
    </label>
  );

  return (
    <main className="flex min-h-screen flex-col items-center justify-center p-6 pt-24 relative overflow-hidden bg-background">
      <LandingHeader />

      <div className="absolute top-0 left-0 w-full h-full overflow-hidden pointer-events-none opacity-[0.4]">
        <div className="absolute -top-64 -left-64 w-[800px] h-[800px] bg-secondary rounded-full blur-3xl mix-blend-multiply" />
        <div className="absolute -bottom-64 -right-64 w-[600px] h-[600px] bg-[#d7ccc8] rounded-full blur-3xl mix-blend-multiply opacity-50" />
      </div>

      <div className="w-full max-w-md z-10 space-y-8 bg-card p-10 rounded-xl shadow-xl shadow-primary/5 border border-border">
        <div className="space-y-3 text-center">
          <div className="mx-auto w-16 h-16 rounded-2xl bg-secondary flex items-center justify-center mb-6 shadow-sm border border-border">
            {mode === "sso" ? <Gift className="w-8 h-8 text-primary" /> : <Cpu className="w-8 h-8 text-primary" />}
          </div>
          <h1 className="text-3xl font-semibold tracking-tight text-foreground">
            {mode === "sso" ? t("loginTitle") : t("apiKeyTitle")}
          </h1>
          <p className="text-sm text-muted-foreground">
            {mode === "sso" ? t("adminDescription") : t("apiKeyDescription")}
          </p>
        </div>

        <div className="grid grid-cols-2 gap-1 p-1 rounded-lg bg-secondary/60 border border-border">
          <button
            type="button"
            onClick={() => { setMode("sso"); setError(null); setSessionExpired(false); }}
            className={`flex items-center justify-center gap-2 py-2 rounded-md text-xs font-semibold transition-all ${
              mode === "sso" ? "bg-card text-foreground shadow-sm" : "text-muted-foreground hover:text-foreground"
            }`}
          >
            <LogIn className="w-3.5 h-3.5" />
            {t("ssoTab")}
          </button>
          <button
            type="button"
            onClick={() => { setMode("apiKey"); setError(null); setSessionExpired(false); }}
            className={`flex items-center justify-center gap-2 py-2 rounded-md text-xs font-semibold transition-all ${
              mode === "apiKey" ? "bg-card text-foreground shadow-sm" : "text-muted-foreground hover:text-foreground"
            }`}
          >
            <Key className="w-3.5 h-3.5" />
            {t("apiKeyTab")}
          </button>
        </div>

        {error && (
          <div className={`px-4 py-3 rounded-lg text-xs font-medium flex items-center gap-2 border ${
            sessionExpired
              ? "bg-secondary/60 border-border text-muted-foreground"
              : "bg-destructive/10 border-destructive/20 text-destructive"
          }`}>
            {sessionExpired ? <Clock className="w-4 h-4 flex-shrink-0" /> : <AlertTriangle className="w-4 h-4 flex-shrink-0" />}
            <span>{error}</span>
          </div>
        )}

        {mode === "sso" ? (
          <div className="space-y-6 pt-2">
            {rememberChoice}
            {/* Route serveur qui redirige vers Yowyob One ID : balise <a>, pas Link. */}
            <a
              href={ssoLoginUrl()}
              onClick={() => setRemember(remember)}
              className="inline-flex items-center justify-center gap-2 whitespace-nowrap rounded-lg text-sm font-medium transition-all shadow-md bg-primary text-primary-foreground hover:bg-primary/90 h-12 px-4 py-2 w-full active:scale-[0.98]"
            >
              <LogIn className="w-4 h-4" />
              {t("ssoLogin")}
            </a>
            <p className="text-center text-xs text-muted-foreground">
              {t("ssoCreatePrompt")}{" "}
              <a
                href={ssoLoginUrl("create")}
                onClick={() => setRemember(remember)}
                className="font-medium text-primary hover:underline underline-offset-4"
              >
                {t("ssoCreate")}
              </a>
            </p>
            <p className="text-center text-[11px] leading-relaxed text-muted-foreground/80">{t("ssoHint")}</p>
          </div>
        ) : (
          <form onSubmit={handleApiKeyLogin} className="space-y-6 pt-2">
            <div className="space-y-2">
              <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground ml-1">
                {t("apiKeyLabel")}
              </label>
              <div className="relative">
                <span className="absolute left-3 top-3.5 text-muted-foreground/60">
                  <Key className="w-5 h-5" />
                </span>
                <input
                  type={showApiKey ? "text" : "password"}
                  placeholder="sk_live_..."
                  value={apiKey}
                  onChange={(e) => setApiKey(e.target.value)}
                  required
                  className="flex h-12 w-full rounded-lg border border-border bg-background pl-10 pr-11 py-2 text-sm shadow-sm transition-all placeholder:text-muted-foreground/50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary/20 focus-visible:border-primary"
                />
                <button
                  type="button"
                  onClick={() => setShowApiKey((v) => !v)}
                  tabIndex={-1}
                  aria-label={showApiKey ? "Masquer la clé" : "Afficher la clé"}
                  className="absolute right-3 top-3.5 text-muted-foreground/60 hover:text-foreground transition-colors"
                >
                  {showApiKey ? <EyeOff className="w-5 h-5" /> : <Eye className="w-5 h-5" />}
                </button>
              </div>
            </div>
            {rememberChoice}
            <button
              type="submit"
              disabled={!apiKey.trim()}
              className="inline-flex items-center justify-center whitespace-nowrap rounded-lg text-sm font-medium transition-all shadow-md bg-primary text-primary-foreground hover:bg-primary/90 h-12 px-4 py-2 w-full disabled:pointer-events-none disabled:opacity-50 active:scale-[0.98]"
            >
              {t("unlockPortal")}
            </button>
          </form>
        )}
      </div>

      <div className="absolute bottom-8 text-center w-full text-xs text-muted-foreground/60 tracking-wider">
        {t("footer")} &copy; {new Date().getFullYear()}
      </div>
    </main>
  );
}
