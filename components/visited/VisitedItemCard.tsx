import React from "react";
import { Image, StyleSheet, Text, View } from "react-native";

export type VisitedItem = {
  id: string;
  name: string;
  notes?: string;
  cost?: string;
  days?: string;
  image?: string;
};

export default function VisitedItemCard({ item }: { item: VisitedItem }) {
  return (
    <View style={styles.card}>
      {item.image && <Image source={{ uri: item.image }} style={styles.img} />}

      <Text style={styles.title}>{item.name}</Text>
      <Text style={styles.note}>{item.notes}</Text>
      <Text style={styles.cost}>Cost: ${item.cost}</Text>
      <Text style={styles.days}>Days: {item.days}</Text>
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
  img: { width: "100%", height: 160, borderRadius: 12, marginBottom: 10 },
  title: { color: "white", fontSize: 20, fontWeight: "700" },
  note: { color: "#aacdd1", marginTop: 6 },
  cost: { color: "#00A8CC", marginTop: 6 },
  days: { color: "#FF6F61", marginTop: 4 },
});
