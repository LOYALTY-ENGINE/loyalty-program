"use client";

import { useEffect } from "react";
import { Loader2 } from "lucide-react";
import { useTranslations } from "next-intl";
import { AuthCard } from "@/components/AuthCard";
import { ssoLoginUrl } from "@/lib/sso";

/**
 * L'inscription se fait sur Yowyob One ID. Cette page ne sert plus qu'à ne pas casser les
 * liens existants vers /register : elle ouvre directement la création de compte.
 */
export default function RegisterPage() {
  const t = useTranslations("Login");

  useEffect(() => {
    window.location.replace(ssoLoginUrl("create"));
  }, []);

  return (
    <AuthCard icon={<Loader2 className="w-8 h-8 text-primary animate-spin" />} title={t("ssoCreate")}>
      <p role="status" className="text-center text-sm text-muted-foreground">
        {t("redirecting")}
      </p>
    </AuthCard>
  );
}
