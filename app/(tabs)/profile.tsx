import React, { useState, useEffect } from "react";
import {
  View,
  Text,
  StyleSheet,
  TouchableOpacity,
  TextInput,
  Image,
} from "react-native";
import AsyncStorage from "@react-native-async-storage/async-storage";
import theme from "../../utils/theme";

export default function Profile() {
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [memberSince, setMemberSince] = useState("");

  // Load saved data
  useEffect(() => {
    loadProfile();
  }, []);

  const loadProfile = async () => {
    try {
      const savedName = await AsyncStorage.getItem("profile_name");
      const savedEmail = await AsyncStorage.getItem("profile_email");
      const savedMemberSince = await AsyncStorage.getItem("profile_memberSince");

      if (savedName) setName(savedName);
      if (savedEmail) setEmail(savedEmail);
      if (savedMemberSince) setMemberSince(savedMemberSince);
    } catch (err) {
      console.log("Error loading profile", err);
    }
  };

  // Save data
  const saveProfile = async () => {
    try {
      await AsyncStorage.setItem("profile_name", name);
      await AsyncStorage.setItem("profile_email", email);
      await AsyncStorage.setItem("profile_memberSince", memberSince);
      alert("Profile saved!");
    } catch (err) {
      console.log("Error saving profile", err);
    }
  };

  return (
    <View style={styles.container}>
      {/* HEADER */}
      <View style={styles.header}>
        <Image
          source={{ uri: "https://i.imgur.com/7kYJ5kH.png" }}
          style={styles.avatar}
        />
        <Text style={styles.headerText}>Your Profile</Text>
      </View>

      {/* FORM */}
      <View style={styles.form}>
        <View style={styles.card}>
          <Text style={styles.label}>Name</Text>
          <TextInput
            style={styles.input}
            value={name}
            onChangeText={setName}
            placeholder="Enter your name"
            placeholderTextColor="#8cb3d9"
          />
        </View>

        <View style={styles.card}>
          <Text style={styles.label}>Email</Text>
          <TextInput
            style={styles.input}
            value={email}
            onChangeText={setEmail}
            placeholder="Enter your email"
            placeholderTextColor="#8cb3d9"
          />
        </View>

        <View style={styles.card}>
          <Text style={styles.label}>Member Since</Text>
          <TextInput
            style={styles.input}
            value={memberSince}
            onChangeText={setMemberSince}
            placeholder="Year"
            placeholderTextColor="#8cb3d9"
          />
        </View>

        {/* SAVE BUTTON */}
        <TouchableOpacity style={styles.saveBtn} onPress={saveProfile}>
          <Text style={styles.saveText}>Save Profile</Text>
        </TouchableOpacity>

        {/* LOGOUT */}
        <TouchableOpacity style={styles.logoutBtn}>
          <Text style={styles.logoutText}>Log Out</Text>
        </TouchableOpacity>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: "#CAF0F8" },

  header: {
    backgroundColor: "#0096C7",
    paddingTop: 60,
    paddingBottom: 40,
    borderBottomLeftRadius: 40,
    borderBottomRightRadius: 40,
    alignItems: "center",
    elevation: 6,
  },

  headerText: {
    fontSize: 32,
    color: "white",
    fontWeight: "800",
    marginTop: 10,
  },

  avatar: {
    width: 100,
    height: 100,
    borderRadius: 50,
    borderWidth: 3,
    borderColor: "#fff",
  },

  form: { padding: 20 },

  card: {
    backgroundColor: "white",
    padding: 18,
    borderRadius: 15,
    marginVertical: 10,
    elevation: 3,
  },

  label: {
    fontSize: 14,
    color: "#005f8a",
    fontWeight: "700",
  },

  input: {
    fontSize: 18,
    marginTop: 6,
    color: "#003049",
    fontWeight: "600",
    paddingVertical: 6,
  },

  saveBtn: {
    backgroundColor: "#00B4D8",
    marginTop: 20,
    padding: 15,
    borderRadius: 15,
  },

  saveText: {
    color: "white",
    fontSize: 18,
    fontWeight: "800",
    textAlign: "center",
  },

  logoutBtn: {
    backgroundColor: "#FF4D6D",
    marginTop: 10,
    padding: 15,
    borderRadius: 15,
  },

  logoutText: {
    color: "white",
    fontWeight: "800",
    textAlign: "center",
    fontSize: 16,
  },
});
