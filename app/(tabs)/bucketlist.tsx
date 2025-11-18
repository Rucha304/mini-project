import React, { useState } from "react";
import {
  FlatList,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
  Modal,
  TextInput,
} from "react-native";
import { Ionicons } from "@expo/vector-icons";
import { useTheme } from "../../utils/ThemeContext";

type BucketItem = {
  id: string;
  url: string;
  location: string;
  bestTime: string;
};

export default function BucketList() {
  const [items, setItems] = useState<BucketItem[]>([]);
  const [modalVisible, setModalVisible] = useState(false);

  const [url, setUrl] = useState("");
  const [location, setLocation] = useState("");
  const [bestTime, setBestTime] = useState("");

  const { theme, colors } = useTheme();
  const isDark = theme === "dark";

  const addItem = () => {
    if (!url || !location || !bestTime) return;

    const newItem: BucketItem = {
      id: Date.now().toString(),
      url,
      location,
      bestTime,
    };

    setItems((prev) => [...prev, newItem]);
    setUrl("");
    setLocation("");
    setBestTime("");
    setModalVisible(false);
  };

  return (
    <View style={[styles.bg, { backgroundColor: colors.background }]}>
      <View style={[
        styles.overlay,
        { backgroundColor: isDark ? "rgba(0,0,0,0.5)" : "rgba(0,0,0,0.25)" }
      ]}>
        <Text style={[styles.title, { color: colors.title }]}>
          Your Bucket List
        </Text>

        <FlatList
          data={items}
          keyExtractor={(item) => item.id}
          contentContainerStyle={{ paddingBottom: 120 }}
          renderItem={({ item }) => (
            <View style={[styles.card, { backgroundColor: colors.card }]}>
              <Text style={[styles.cardTitle, { color: colors.text }]}>
                {item.location}
              </Text>
              <Text style={[styles.cardText, { color: colors.text }]}>
                🌍 URL: {item.url}
              </Text>
              <Text style={[styles.cardText, { color: colors.text }]}>
                🕒 Best Time: {item.bestTime}
              </Text>
            </View>
          )}
          ListEmptyComponent={
            <Text style={[styles.empty, { color: colors.text }]}>
              Add places you want to visit.
            </Text>
          }
        />

        {/* Add button */}
        <TouchableOpacity
          style={[styles.addButton, { backgroundColor: colors.button }]}
          onPress={() => setModalVisible(true)}
        >
          <Ionicons name="add" size={32} color="#fff" />
        </TouchableOpacity>

        {/* MODAL */}
        <Modal visible={modalVisible} animationType="slide" transparent>
          <View style={styles.modalBackground}>
            <View style={[
              styles.modalContainer,
              { backgroundColor: colors.card }
            ]}>
              <Text style={[styles.modalTitle, { color: colors.title }]}>
                Add to Bucket List
              </Text>

              <TextInput
                placeholder="Paste URL"
                placeholderTextColor="#888"
                style={[styles.input, {
                  backgroundColor: isDark ? "#002b3a" : "#f2f2f2",
                  color: colors.text
                }]}
                value={url}
                onChangeText={setUrl}
              />

              <TextInput
                placeholder="Location"
                placeholderTextColor="#888"
                style={[styles.input, {
                  backgroundColor: isDark ? "#002b3a" : "#f2f2f2",
                  color: colors.text
                }]}
                value={location}
                onChangeText={setLocation}
              />

              <TextInput
                placeholder="Best Time to Visit"
                placeholderTextColor="#888"
                style={[styles.input, {
                  backgroundColor: isDark ? "#002b3a" : "#f2f2f2",
                  color: colors.text
                }]}
                value={bestTime}
                onChangeText={setBestTime}
              />

              <TouchableOpacity
                style={[styles.saveBtn, { backgroundColor: colors.button }]}
                onPress={addItem}
              >
                <Text style={styles.saveBtnText}>Save</Text>
              </TouchableOpacity>

              <TouchableOpacity
                style={styles.cancelBtn}
                onPress={() => setModalVisible(false)}
              >
                <Text style={[styles.cancelBtnText, { color: "red" }]}>
                  Cancel
                </Text>
              </TouchableOpacity>
            </View>
          </View>
        </Modal>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  bg: { flex: 1 },
  overlay: { flex: 1, padding: 20 },
  title: {
    fontSize: 32,
    fontWeight: "800",
    textAlign: "center",
    marginBottom: 20,
    marginTop: 10,
  },
  empty: {
    marginTop: 40,
    fontSize: 16,
    textAlign: "center",
  },
  card: {
    padding: 15,
    borderRadius: 12,
    marginVertical: 8,
  },
  cardTitle: {
    fontSize: 20,
    fontWeight: "bold",
  },
  cardText: {
    fontSize: 15,
    marginTop: 4,
  },
  addButton: {
    position: "absolute",
    bottom: 30,
    right: 20,
    width: 60,
    height: 60,
    borderRadius: 30,
    justifyContent: "center",
    alignItems: "center",
  },
  modalBackground: {
    flex: 1,
    backgroundColor: "rgba(0,0,0,0.4)",
    justifyContent: "center",
    padding: 20,
  },
  modalContainer: {
    padding: 20,
    borderRadius: 15,
  },
  modalTitle: {
    fontSize: 22,
    fontWeight: "bold",
    marginBottom: 15,
  },
  input: {
    padding: 12,
    borderRadius: 10,
    marginBottom: 12,
  },
  saveBtn: {
    padding: 12,
    borderRadius: 10,
    marginTop: 10,
  },
  saveBtnText: {
    color: "#fff",
    fontWeight: "bold",
    textAlign: "center",
  },
  cancelBtn: { padding: 12, marginTop: 10 },
  cancelBtnText: {
    textAlign: "center",
    fontWeight: "bold",
  },
});
