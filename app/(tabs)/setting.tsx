import React from "react";
import {
  View,
  Text,
  StyleSheet,
  Switch,
  TouchableOpacity,
  ScrollView,
} from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { useTheme } from "../../utils/ThemeContext";

export default function Settings() {
  const { isDark, toggleTheme, colors } = useTheme();

  return (
    <ScrollView style={[styles.container, { backgroundColor: colors.background }]}>
      {/* HEADER */}
      <View style={[styles.header, { backgroundColor: colors.title }]}>
        <Text style={styles.title}>Settings</Text>
      </View>

      {/* GENERAL */}
      <Text style={[styles.sectionTitle, { color: colors.text }]}>General</Text>

      <View style={[styles.card, { backgroundColor: colors.card }]}>
        {/* DARK MODE TOGGLE */}
        <View style={[styles.row, { borderBottomColor: "#8882" }]}>
          <View style={styles.rowLeft}>
            <Ionicons name="moon" size={22} color={colors.title} />
            <Text style={[styles.rowText, { color: colors.text }]}>
              Dark Mode
            </Text>
          </View>

          <Switch
            value={isDark}
            onValueChange={toggleTheme}
            trackColor={{ true: "#00B4D8", false: "#ccc" }}
            thumbColor={isDark ? "#00A8CC" : "#f4f3f4"}
          />
        </View>

        {/* NOTIFICATIONS */}
        <View style={[styles.row, { borderBottomColor: "#8882" }]}>
          <View style={styles.rowLeft}>
            <Ionicons name="notifications" size={22} color={colors.title} />
            <Text style={[styles.rowText, { color: colors.text }]}>
              Notifications
            </Text>
          </View>

          <Switch
            value={true}
            trackColor={{ true: "#00B4D8", false: "#ccc" }}
            thumbColor={"#0077B6"}
          />
        </View>
      </View>

      {/* ACCOUNT */}
      <Text style={[styles.sectionTitle, { color: colors.text }]}>Account</Text>

      <TouchableOpacity
        style={[styles.cardButton, { backgroundColor: colors.card }]}
      >
        <Ionicons name="person-circle" size={24} color={colors.title} />
        <Text style={[styles.cardButtonText, { color: colors.text }]}>
          Edit Profile
        </Text>
      </TouchableOpacity>

      <TouchableOpacity
        style={[styles.cardButton, { backgroundColor: colors.card }]}
      >
        <Ionicons name="key" size={24} color={colors.title} />
        <Text style={[styles.cardButtonText, { color: colors.text }]}>
          Change Password
        </Text>
      </TouchableOpacity>

      {/* INFO */}
      <Text style={[styles.sectionTitle, { color: colors.text }]}>
        Information
      </Text>

      <TouchableOpacity
        style={[styles.cardButton, { backgroundColor: colors.card }]}
      >
        <Ionicons name="information-circle" size={24} color={colors.title} />
        <Text style={[styles.cardButtonText, { color: colors.text }]}>
          About
        </Text>
      </TouchableOpacity>

      <TouchableOpacity
        style={[styles.cardButton, { backgroundColor: colors.card }]}
      >
        <Ionicons name="shield-checkmark" size={24} color={colors.title} />
        <Text style={[styles.cardButtonText, { color: colors.text }]}>
          Privacy Policy
        </Text>
      </TouchableOpacity>

      <TouchableOpacity
        style={[styles.cardButton, { backgroundColor: colors.card }]}
      >
        <Ionicons name="help-circle" size={24} color={colors.title} />
        <Text style={[styles.cardButtonText, { color: colors.text }]}>
          Help & Support
        </Text>
      </TouchableOpacity>

      {/* LOGOUT */}
      <TouchableOpacity style={styles.logoutBtn}>
        <Text style={styles.logoutText}>Log Out</Text>
      </TouchableOpacity>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },

  header: {
    paddingTop: 60,
    paddingBottom: 30,
    alignItems: "center",
    borderBottomLeftRadius: 30,
    borderBottomRightRadius: 30,
    marginBottom: 20,
    elevation: 4,
  },

  title: {
    fontSize: 32,
    fontWeight: "800",
    color: "white",
    letterSpacing: 1,
  },

  sectionTitle: {
    fontSize: 18,
    fontWeight: "700",
    marginLeft: 20,
    marginTop: 10,
    marginBottom: 5,
  },

  card: {
    paddingVertical: 10,
    marginHorizontal: 20,
    borderRadius: 15,
    marginBottom: 20,
    elevation: 3,
  },

  row: {
    paddingHorizontal: 15,
    paddingVertical: 14,
    flexDirection: "row",
    justifyContent: "space-between",
    alignItems: "center",
    borderBottomWidth: 1,
  },

  rowLeft: {
    flexDirection: "row",
    alignItems: "center",
  },

  rowText: {
    fontSize: 16,
    marginLeft: 10,
    fontWeight: "600",
  },

  cardButton: {
    paddingVertical: 15,
    paddingHorizontal: 20,
    marginHorizontal: 20,
    borderRadius: 15,
    marginBottom: 12,
    flexDirection: "row",
    alignItems: "center",
    elevation: 2,
  },

  cardButtonText: {
    fontSize: 16,
    marginLeft: 10,
    fontWeight: "600",
  },

  logoutBtn: {
    backgroundColor: "#FF4D6D",
    marginTop: 30,
    padding: 15,
    borderRadius: 15,
    marginHorizontal: 20,
    marginBottom: 40,
  },

  logoutText: {
    color: "white",
    textAlign: "center",
    fontWeight: "800",
    fontSize: 16,
  },
});
