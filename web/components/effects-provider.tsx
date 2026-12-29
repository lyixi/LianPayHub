"use client";

import { createContext, useContext, useEffect, useState, type ReactNode } from "react";

const EnhancedEffects = createContext(false);

export function useEnhancedEffects() {
  return useContext(EnhancedEffects);
}

export function EffectsProvider({ children }: { children: ReactNode }) {
  const [enhanced, setEnhanced] = useState(false);

  useEffect(() => {
    const motion = matchMedia("(prefers-reduced-motion: reduce)");
    const desktop = matchMedia("(min-width: 900px)");
    const device = navigator as Navigator & { deviceMemory?: number; connection?: { saveData?: boolean } };
    const eligible = () => desktop.matches && !motion.matches &&
      !(device.hardwareConcurrency > 0 && device.hardwareConcurrency <= 4) &&
      !(device.deviceMemory !== undefined && device.deviceMemory <= 4) &&
      !device.connection?.saveData;
    const update = () => {
      setEnhanced(eligible());
    };
    update();
    desktop.addEventListener("change", update);
    motion.addEventListener("change", update);
    return () => {
      desktop.removeEventListener("change", update);
      motion.removeEventListener("change", update);
    };
  }, []);

  return <EnhancedEffects.Provider value={enhanced}>
    <div className="glass-root" data-effects={enhanced ? "enhanced" : "reduced"}>{children}</div>
  </EnhancedEffects.Provider>;
}
