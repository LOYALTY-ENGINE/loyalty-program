"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { Loader2, PlusCircle } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { memberApi, type WalletResponse } from "@/lib/api";

type Notice = "completed" | "pending" | "cancelled" | "expired";

const pendingKey = (memberId: string) => `loyalty_topup_${memberId}`;

/**
 * Recharge d'un wallet par la caisse Yowyob : le navigateur part sur la page de paiement, puis
 * revient ici avec ?checkout={id}&status=…. Ce statut n'est qu'indicatif : seul le backend, qui
 * relit le paiement, décide du crédit. La référence est aussi gardée en session, pour le payeur
 * qui revient par un autre chemin.
 */
export function TopUpForm({ wallet, onCredited }: { wallet: WalletResponse; onCredited: () => void }) {
  const t = useTranslations("TopUp");
  const locale = useLocale();
  const { memberId } = wallet;
  const [amount, setAmount] = useState("");
  const [busy, setBusy] = useState(false);
  const [reference, setReference] = useState<string | null>(null);
  const [notice, setNotice] = useState<Notice | null>(null);
  const [error, setError] = useState<string | null>(null);
  const resumed = useRef(false);

  const confirm = useCallback(
    async (ref: string) => {
      setBusy(true);
      setError(null);
      setReference(ref);
      try {
        const { status } = await memberApi.confirmTopUp(memberId, ref);
        if (status === "PENDING" || status === "INITIATED") {
          setNotice("pending");
          return;
        }
        sessionStorage.removeItem(pendingKey(memberId));
        setReference(null);
        setNotice(status === "COMPLETED" ? "completed" : status === "EXPIRED" ? "expired" : "cancelled");
        if (status === "COMPLETED") onCredited();
      } catch (err) {
        // La référence est conservée : la vérification peut être relancée sans repayer.
        setNotice(null);
        setError(err instanceof Error ? err.message : t("error"));
      } finally {
        setBusy(false);
      }
    },
    [memberId, onCredited, t]
  );

  useEffect(() => {
    if (resumed.current) return;
    resumed.current = true;
    const params = new URLSearchParams(window.location.search);
    const returned = params.get("checkout");
    if (returned) {
      params.delete("checkout");
      params.delete("status");
      const query = params.toString();
      window.history.replaceState(null, "", window.location.pathname + (query ? `?${query}` : ""));
    }
    const ref = returned ?? sessionStorage.getItem(pendingKey(memberId));
    // eslint-disable-next-line react-hooks/set-state-in-effect -- reprise unique au retour du paiement
    if (ref) void confirm(ref);
  }, [memberId, confirm]);

  const submit = async (event: React.FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const topUp = await memberApi.topUp(memberId, Number(amount));
      sessionStorage.setItem(pendingKey(memberId), topUp.reference);
      if (topUp.redirectUrl) {
        window.location.assign(topUp.redirectUrl);
        return;
      }
      setAmount("");
      await confirm(topUp.reference);
    } catch (err) {
      setError(err instanceof Error ? err.message : t("error"));
      setBusy(false);
    }
  };

  if (wallet.currencyCode !== "XAF" || wallet.status === "FROZEN" || wallet.status === "CLOSED") return null;

  return (
    <form onSubmit={submit} className="space-y-2 border-t border-border pt-4">
      <label htmlFor="topup-amount" className="text-xs font-semibold text-muted-foreground">
        {t("label")}
      </label>
      <div className="flex gap-2">
        <input
          id="topup-amount"
          type="number"
          inputMode="decimal"
          min="1"
          step="0.01"
          required
          value={amount}
          onChange={(e) => setAmount(e.target.value)}
          placeholder={(5000).toLocaleString(locale)}
          className="min-w-0 flex-1 rounded-xl border border-border bg-background px-3 py-2 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-primary/30"
        />
        <button
          type="submit"
          disabled={busy}
          className="inline-flex items-center gap-2 rounded-xl bg-primary px-4 py-2 text-xs font-bold text-primary-foreground hover:bg-primary/90 disabled:opacity-50"
        >
          {busy ? <Loader2 className="w-4 h-4 animate-spin" /> : <PlusCircle className="w-4 h-4" />}
          {t("submit")}
        </button>
      </div>
      <p className="text-xs text-muted-foreground">{t("hint")}</p>
      {notice && (
        <p role="status" className="text-xs font-medium text-foreground">
          {t(notice)}
        </p>
      )}
      {error && (
        <p role="alert" className="text-xs text-destructive">
          {error}
        </p>
      )}
      {reference && !busy && (
        <button
          type="button"
          onClick={() => confirm(reference)}
          className="text-xs font-bold text-primary hover:underline"
        >
          {t("verify")}
        </button>
      )}
    </form>
  );
}
