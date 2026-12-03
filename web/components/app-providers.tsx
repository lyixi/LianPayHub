"use client";

import { SiteBackground } from "./site-background";
import { EffectsProvider } from "./effects-provider";

export function AppProviders({ children }: { children: React.ReactNode }) {
  return <EffectsProvider><SiteBackground />{children}</EffectsProvider>;
}
