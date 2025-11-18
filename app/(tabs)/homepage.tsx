import { router } from "expo-router";
import React, { useState } from "react";
import {
  ImageBackground,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
} from "react-native";
import HamburgerMenu from "../../components/HamburgerMenu";
import ScreenWrapper from "../../components/ScreenWrapper";
import { useTheme } from "../../utils/ThemeContext";

export default function Homepage() {
  const [menuVisible, setMenuVisible] = useState(false);
  const { theme } = useTheme();
  const isDark = theme === "dark";

  const uiColors = {
    title: isDark ? "#e0fbfc" : "white",
    subtitle: isDark ? "#bbdce4" : "#D9F3F7",
    button: isDark ? "#0077B6" : "#00A8CC",
    btnText: "white",
    hamburger: isDark ? "#e0fbfc" : "white",
    overlay: isDark ? "rgba(0,0,0,0.45)" : "rgba(0,0,0,0.25)",
  };

  return (
    <ScreenWrapper>
      <HamburgerMenu
        visible={menuVisible}
        onClose={() => setMenuVisible(false)}
      />

      <ImageBackground
        source={{
          uri: "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&w=1200&q=80",
        }}
        style={styles.bg}
        resizeMode="cover"
      >
        {/* Overlay */}
        <View style={[styles.overlay, { backgroundColor: uiColors.overlay }]} />

        {/* HAMBURGER */}
        <TouchableOpacity
          style={styles.hamburger}
          onPress={() => setMenuVisible(true)}
        >
          <Text style={{ fontSize: 32, color: uiColors.hamburger }}>☰</Text>
        </TouchableOpacity>

        {/* MAIN TEXT */}
        <View style={styles.textBox}>
          <Text style={[styles.title, { color: uiColors.title }]}>
            Start Your Journey
          </Text>
          <Text style={[styles.subtitle, { color: uiColors.subtitle }]}>
            Build memories. Plan your next trip.
          </Text>
        </View>

        {/* BUTTON */}
        <TouchableOpacity
          style={[styles.btn, { backgroundColor: uiColors.button }]}
          onPress={() => router.push("/(tabs)/bucketlist")}
        >
          <Text style={[styles.btnText, { color: uiColors.btnText }]}>
            Make a Trip
          </Text>
        </TouchableOpacity>
      </ImageBackground>
    </ScreenWrapper>
  );
}

const styles = StyleSheet.create({
  bg: {
    flex: 1,
    justifyContent: "space-between",
    paddingVertical: 70,
  },
  overlay: {
    ...StyleSheet.absoluteFillObject,
  },
  hamburger: {
    marginLeft: 20,
    marginTop: 10,
    zIndex: 10,
  },
  textBox: {
    paddingHorizontal: 20,
  },
  title: {
    fontSize: 36,
    fontWeight: "800",
  },
  subtitle: {
    marginTop: 8,
    fontSize: 18,
  },
  btn: {
    alignSelf: "center",
    paddingVertical: 14,
    paddingHorizontal: 40,
    borderRadius: 16,
    marginBottom: 30,
  },
  btnText: {
    fontSize: 18,
    fontWeight: "600",
  },
});
