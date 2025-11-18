import React from "react";
import { StyleSheet, Text, View } from "react-native";

export default function WaveHeader({ title }) {
  return (
    <View style={styles.header}>
      <Text style={styles.text}>{title}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  header: {
    paddingVertical: 25,
    backgroundColor: "#001F2D",
    borderBottomLeftRadius: 40,
    borderBottomRightRadius: 40,
    marginBottom: 20,
  },
  text: {
    textAlign: "center",
    color: "white",
    fontSize: 28,
    fontWeight: "700",
  },
});
