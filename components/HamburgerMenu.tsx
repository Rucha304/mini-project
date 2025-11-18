import React from "react";
import {
  Modal,
  View,
  Text,
  TouchableOpacity,
  StyleSheet,
} from "react-native";
import { auth } from "../firebase/firebaseConfig";
import { signOut } from "firebase/auth";
import { router } from "expo-router";

// ---- FIXED PROPS TYPE ----
type HamburgerMenuProps = {
  visible: boolean;
  onClose: () => void;
};

export default function HamburgerMenu({ visible, onClose }: HamburgerMenuProps) {
  const logout = async () => {
    await signOut(auth);
    router.replace("/(auth)/login");
  };

  return (
    <Modal visible={visible} transparent animationType="fade">
      <View style={styles.overlay}>
        <TouchableOpacity style={styles.backdrop} onPress={onClose} />

        <View style={styles.menu}>
          <Text style={styles.title}>Menu</Text>

          <TouchableOpacity
            style={styles.item}
            onPress={() => router.push("/profile")}
          >
            <Text style={styles.text}>Profile</Text>
          </TouchableOpacity>

          <TouchableOpacity
            style={styles.item}
            onPress={() => router.push("/setting")}
          >
            <Text style={styles.text}>Settings</Text>
          </TouchableOpacity>

          <TouchableOpacity style={styles.item} onPress={logout}>
            <Text style={[styles.text, { color: "#FF6F61" }]}>Logout</Text>
          </TouchableOpacity>

          <TouchableOpacity style={styles.closeBtn} onPress={onClose}>
            <Text style={styles.closeText}>Close</Text>
          </TouchableOpacity>
        </View>
      </View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  overlay: { flex: 1 },
  backdrop: {
    ...StyleSheet.absoluteFillObject,
    backgroundColor: "rgba(0,0,0,0.4)",
  },
  menu: {
    marginTop: 100,
    marginHorizontal: 20,
    backgroundColor: "#00334E",
    borderRadius: 16,
    padding: 20,
  },
  title: {
    fontSize: 22,
    color: "white",
    fontWeight: "600",
    marginBottom: 15,
  },
  item: { paddingVertical: 12 },
  text: { fontSize: 18, color: "#F2F2F2" },
  closeBtn: { marginTop: 10, alignSelf: "flex-end" },
  closeText: { fontSize: 16, color: "#aacdd1" },
});
