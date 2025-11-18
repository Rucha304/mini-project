import React, { useState } from "react";
import { Modal, View, Text, TouchableOpacity, StyleSheet } from "react-native";
import Input from "../Input";

export default function AddBucketItemModal({ visible, onClose, onAdd }) {
  const [location, setLocation] = useState("");
  const [url, setUrl] = useState("");
  const [note, setNote] = useState("");

  const save = () => {
    if (!location) return;
    onAdd({ location, url, note });
    setLocation(""); setUrl(""); setNote("");
    onClose();
  };

  return (
    <Modal visible={visible} transparent animationType="slide">
      <View style={styles.overlay}>
        <View style={styles.box}>
          <Text style={styles.title}>Add Bucket Item</Text>

          <Input placeholder="Location" value={location} onChangeText={setLocation} />
          <Input placeholder="URL (optional)" value={url} onChangeText={setUrl} />
          <Input placeholder="Notes" value={note} onChangeText={setNote} />

          <TouchableOpacity style={styles.btn} onPress={save}>
            <Text style={styles.btnText}>Add</Text>
          </TouchableOpacity>

          <TouchableOpacity onPress={onClose}>
            <Text style={styles.cancel}>Cancel</Text>
          </TouchableOpacity>
        </View>
      </View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  overlay: { flex: 1, backgroundColor: "rgba(0,0,0,0.4)", justifyContent: "center" },
  box: {
    marginHorizontal: 25,
    backgroundColor: "#00334E",
    padding: 20,
    borderRadius: 16,
  },
  title: { color: "white", fontSize: 20, marginBottom: 10 },
  btn: {
    backgroundColor: "#00A8CC",
    padding: 12,
    borderRadius: 10,
    marginTop: 10,
  },
  btnText: { color: "white", textAlign: "center", fontSize: 16 },
  cancel: { marginTop: 10, color: "#aacdd1", textAlign: "center" },
});
