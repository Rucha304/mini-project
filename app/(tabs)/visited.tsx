import React, { useState } from "react";
import {
  FlatList,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
  ImageBackground,
} from "react-native";
import AddVisitedModal from "../../components/visited/AddVisitedModal";
import VisitedItemCard from "../../components/visited/VisitedItemCard";
import { useTheme } from "../../utils/ThemeContext";

const bgImage =
  "https://images.unsplash.com/photo-1501785888041-af3ef285b470?auto=format&fit=crop&w=1500&q=80";

type VisitedPlace = {
  id: string;
  name: string;
  notes?: string;
  cost?: string;
  days?: string;
  image?: string;
};

export default function Visited() {
  const [visited, setVisited] = useState<VisitedPlace[]>([]);
  const [modalVisible, setModalVisible] = useState(false);

  const { theme, colors } = useTheme();
  const isDark = theme === "dark";

  const handleAddVisited = (place: VisitedPlace) => {
    const newPlace: VisitedPlace = {
      ...place,
      id: place.id || Date.now().toString(),
    };
    setVisited((prev) => [...prev, newPlace]);
    setModalVisible(false);
  };

  return (
    <ImageBackground
      source={{ uri: bgImage }}
      style={styles.bg}
      blurRadius={isDark ? 4 : 2}
    >
      <View
        style={[
          styles.overlay,
          {
            backgroundColor: isDark
              ? "rgba(0,0,0,0.55)"
              : "rgba(0,0,0,0.35)",
          },
        ]}
      >
        <AddVisitedModal
          visible={modalVisible}
          onClose={() => setModalVisible(false)}
          onAdd={handleAddVisited}
        />

        <Text style={[styles.title, { color: colors.title }]}>
          Visited Places
        </Text>

        <FlatList
          data={visited}
          keyExtractor={(item) => item.id}
          renderItem={({ item }) => (
            <VisitedItemCard item={item} isDark={isDark} />
          )}
          ListEmptyComponent={
            <Text style={[styles.empty, { color: colors.text }]}>
              You haven't added any visited places yet.
            </Text>
          }
          contentContainerStyle={{ paddingBottom: 120 }}
        />

        <TouchableOpacity
          style={[styles.addButton, { backgroundColor: colors.button }]}
          onPress={() => setModalVisible(true)}
        >
          <Text style={styles.addButtonText}>+</Text>
        </TouchableOpacity>
      </View>
    </ImageBackground>
  );
}

const styles = StyleSheet.create({
  bg: { flex: 1 },
  overlay: {
    flex: 1,
    padding: 20,
  },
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
  addButton: {
    position: "absolute",
    right: 20,
    bottom: 30,
    width: 60,
    height: 60,
    borderRadius: 30,
    justifyContent: "center",
    alignItems: "center",
    elevation: 6,
  },
  addButtonText: {
    color: "white",
    fontSize: 32,
    marginTop: -2,
  },
});
