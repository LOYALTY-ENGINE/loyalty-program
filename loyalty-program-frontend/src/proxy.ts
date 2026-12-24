import createMiddleware from "next-intl/middleware";
import { routing } from "./i18n/routing";

export default createMiddleware(routing);

export const config = {
  // Match only internationalized pathnames, exclude /backend/* and /api/* proxy paths
  matcher: ['/', '/(fr|en)/:path*', '/((?!backend|api/|_next|_vercel|.*\\..*).*)',],
};
