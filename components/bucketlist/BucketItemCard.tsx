import React from "react";
import { View, Text, StyleSheet } from "react-native";

export default function BucketItemCard({ item }) {
  return (
    <View style={styles.card}>
      <Text style={styles.title}>{item.location}</Text>
      <Text style={styles.url}>{item.url}</Text>
      <Text style={styles.note}>{item.note}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    backgroundColor: "#001F2D",
    padding: 16,
    borderRadius: 14,
    marginBottom: 12,
  },
  title: { color: "white", fontSize: 20, fontWeight: "700" },
  url: { color: "#00A8CC", marginTop: 4, fontSize: 14 },
  note: { color: "#aacdd1", marginTop: 6 },
});
