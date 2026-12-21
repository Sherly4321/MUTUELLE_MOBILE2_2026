import { COLORS } from "../../theme/tokens";
import React from "react";
import Svg, { Path, Rect } from "react-native-svg";

/** Logo du design (public/favicon.svg de responsive-frontend-main). Couleurs d'origine du fichier SVG. */
export const Logo: React.FC<{ size?: number }> = ({ size = 40 }) => (
  <Svg width={size} height={size} viewBox="0 0 48 48">
    <Rect width={48} height={48} rx={13} fill={COLORS.logoBg} />
    <Path d="M12 31V18l12 8 12-8v13M12 18l12-7 12 7" fill="none" stroke={COLORS.logoInk} strokeWidth={3.5} strokeLinecap="round" strokeLinejoin="round" />
    <Path d="M24 26v11" stroke={COLORS.logoInk} strokeWidth={3.5} strokeLinecap="round" />
  </Svg>
);
