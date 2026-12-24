/**
 * sso.ts — connexion par Yowyob One ID (contrat : docs/SSO-CONTRAT.md à la racine du dépôt).
 *
 * Le portail ne gère plus ni mot de passe, ni MFA, ni inscription : ses boutons envoient le
 * navigateur sur les routes SSO du backend, atteintes par le proxy /backend (donc à l'origine
 * du front, pour que le cookie HttpOnly du parcours y soit déposé). Le backend redirige vers
 * Yowyob One ID, qui ramène la personne sur /auth/callback, connectée.
 *
 * Ce sont des routes serveur qui redirigent : à ouvrir avec une balise <a> ordinaire ou
 * window.location, jamais avec le Link de next-intl (qui préfixerait la langue).
 */
import { authApi } from "./api";
import { clearSession, getAccessToken, getRefreshToken } from "./session";

const SSO_BASE = "/backend/api/v1/auth/sso";

/**
 * @param prompt "create" ouvre directement la création de compte ; "login" redemande la
 *               connexion même si une session Yowyob One ID est déjà ouverte ;
 *               "select_account" montre le choix de l'organisation et de l'agence.
 * @param target organisation et agence à ouvrir directement, si la personne y a accès.
 */
export function ssoLoginUrl(
    prompt?: "login" | "create" | "select_account",
    target?: { organizationId: string; agencyId?: string | null }
): string {
    const query = new URLSearchParams();
    if (prompt) query.set("prompt", prompt);
    if (target) query.set("organization_id", target.organizationId);
    if (target?.agencyId) query.set("agency_id", target.agencyId);
    const search = query.toString();
    return search ? `${SSO_BASE}/start?${search}` : `${SSO_BASE}/start`;
}

/** Ferme la session Yowyob One ID, puis revient sur la page de connexion du portail. */
export const SSO_LOGOUT_URL = `${SSO_BASE}/logout`;

/**
 * Déconnexion complète, dans cet ordre :
 * 1. révocation des jetons côté KernelCore (best-effort : une panne ne retient personne) ;
 * 2. purge de la session locale ;
 * 3. fermeture de la session Yowyob One ID — sans elle, le prochain clic sur « Connexion »
 *    reconnecterait la personne sans rien lui demander.
 *
 * Une session par clé API développeur n'a rien à révoquer ni à fermer côté Yowyob One ID.
 */
export async function signOut(): Promise<void> {
    const hadUserSession = Boolean(getAccessToken());
    if (hadUserSession) {
        try {
            await authApi.logout(getRefreshToken() ?? undefined);
        } catch {
            // révocation best-effort : la déconnexion locale a lieu quoi qu'il arrive
        }
    }
    clearSession();
    window.location.href = hadUserSession ? SSO_LOGOUT_URL : "/";
}
