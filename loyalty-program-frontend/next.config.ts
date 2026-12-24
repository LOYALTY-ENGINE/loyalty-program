import path from "path";
import type { NextConfig } from "next";
import createNextIntlPlugin from "next-intl/plugin";

const withNextIntl = createNextIntlPlugin("./src/i18n/request.ts");

const nextConfig: NextConfig = {
  output: "standalone",
  turbopack: {
    root: path.join(__dirname),
  },
  async rewrites() {
    const api = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8081";
    return [
      {
        // Adresse conventionnelle des applications Yowyob : le lanceur des autres applications y
        // envoie la personne avec ?organization_id=…&agency_id=…
        source: "/api/auth/sso/start",
        destination: `${api}/api/v1/auth/sso/start`,
      },
      {
        source: "/backend/:path*",
        destination: `${api}/:path*`,
      },
    ];
  },
};

export default withNextIntl(nextConfig);
