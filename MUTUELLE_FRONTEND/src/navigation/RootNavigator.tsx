import React from "react";
import { NavigationContainer } from "@react-navigation/native";
import { createNativeStackNavigator, NativeStackScreenProps } from "@react-navigation/native-stack";
import { useSession } from "../session/SessionContext";
import { Workspace } from "../components/layout/Workspace";
import { Loader } from "../components/ui";
import LoginScreen from "../screens/auth/LoginScreen";
import AdhesionScreen from "../screens/auth/AdhesionScreen";
import DashboardScreen from "../screens/admin/DashboardScreen";
import MemberHomeScreen from "../screens/member/MemberHomeScreen";
import MemberHistoryScreen from "../screens/member/MemberHistoryScreen";
import MemberDemandesScreen from "../screens/member/MemberDemandesScreen";
import HubScreen from "../screens/shared/HubScreen";
import AssistantScreen from "../screens/shared/AssistantScreen";
import ProfileScreen from "../screens/shared/ProfileScreen";
import FeatureScreen from "../screens/shared/FeatureScreen";
import type { AppStackParamList, AuthStackParamList, NavKey } from "./types";

const AuthStack = createNativeStackNavigator<AuthStackParamList>();
const AppStack = createNativeStackNavigator<AppStackParamList>();

function shell<P extends object>(Component: React.ComponentType<P>, active: NavKey) {
  const Wrapped = (props: P) => <Workspace active={active}><Component {...props} /></Workspace>;
  Wrapped.displayName = `Workspace(${active})`;
  return Wrapped;
}

const AccueilAdmin = shell(DashboardScreen, "Accueil");
const AccueilMembre = shell(MemberHomeScreen, "Accueil");
const Hub = shell(HubScreen, "Hub");
const Historique = shell(MemberHistoryScreen, "Historique");
const Demandes = shell(MemberDemandesScreen, "Demandes");
const Assistant = shell(AssistantScreen, "Assistant");
const Profil = shell(ProfileScreen, "Profil");
const Feature = (props: NativeStackScreenProps<AppStackParamList, "Feature">) => (
  <Workspace active="Hub" activeFeature={props.route.params.key}><FeatureScreen {...props} /></Workspace>
);

const linking = {
  prefixes: [],
  config: { screens: { Login: "connexion", Adhesion: "adhesion", Accueil: "", Hub: "gestion", Historique: "historique", Demandes: "mes-demandes", Assistant: "assistant", Profil: "profil", Feature: "fonction/:key" } },
};

/** Non connecté → connexion ; connecté → espace du rôle (une pile, coque Workspace). */
export default function RootNavigator() {
  const { user, espace, restoring } = useSession();
  if (restoring) return <Loader full label="Ouverture de votre espace…" />;
  return (
    <NavigationContainer linking={linking} documentTitle={{ formatter: () => "Mutuelle ENSPY" }}>
      {!user ? (
        <AuthStack.Navigator screenOptions={{ headerShown: false }}>
          <AuthStack.Screen name="Login" component={LoginScreen} />
          <AuthStack.Screen name="Adhesion" component={AdhesionScreen} />
        </AuthStack.Navigator>
      ) : (
        <AppStack.Navigator key={espace ?? "none"} screenOptions={{ headerShown: false, animation: "fade" }}>
          <AppStack.Screen name="Accueil" component={espace === "membre" ? AccueilMembre : AccueilAdmin} />
          {espace !== "membre" ? <AppStack.Screen name="Hub" component={Hub} /> : <><AppStack.Screen name="Historique" component={Historique} /><AppStack.Screen name="Demandes" component={Demandes} /></>}
          <AppStack.Screen name="Assistant" component={Assistant} />
          <AppStack.Screen name="Profil" component={Profil} />
          {espace !== "membre" ? <AppStack.Screen name="Feature" component={Feature} /> : null}
        </AppStack.Navigator>
      )}
    </NavigationContainer>
  );
}
