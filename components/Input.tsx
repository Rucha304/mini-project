import React from "react";
import { StyleSheet, TextInput } from "react-native";

export default function Input({ ...props }) {
  return <TextInput style={styles.input} placeholderTextColor="#aacdd1" {...props} />;
}

const styles = StyleSheet.create({
  input: {
    width: "100%",
    padding: 12,
    borderRadius: 10,
    backgroundColor: "rgba(255,255,255,0.15)",
    marginBottom: 12,
    color: "white",
    fontSize: 16,
  },
});
