import React, { useEffect, useState } from "react";
import { registerRootComponent } from "expo";
import { preloadTheme } from "./src/theme/themeStore";

/**
 * Démarrage : le thème enregistré (Paramètres › Apparence) est lu AVANT de charger l'application,
 * pour que tous les styles soient construits avec les bonnes couleurs.
 */
function Bootstrap() {
  const [App, setApp] = useState<React.ComponentType | null>(null);
  useEffect(() => {
    preloadTheme().finally(() => {
      // Chargement différé volontaire : App (et tokens.ts) ne sont évalués qu'après preloadTheme.
      // eslint-disable-next-line @typescript-eslint/no-require-imports
      const mod = require("./App") as { default: React.ComponentType };
      setApp(() => mod.default);
    });
  }, []);
  return App ? React.createElement(App) : null;
}

registerRootComponent(Bootstrap);
