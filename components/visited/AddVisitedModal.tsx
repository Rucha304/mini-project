import React, { useState } from "react";
import { Modal, View, Text, TouchableOpacity, StyleSheet } from "react-native";
import * as ImagePicker from "expo-image-picker";
import Input from "../Input";

type AddVisitedModalProps = {
  visible: boolean;
  onClose: () => void;
  onAdd: (place: {
    id: string;
    name: string;
    notes?: string;
    cost?: string;
    days?: string;
    image?: string;
  }) => void;
};

export default function AddVisitedModal({
  visible,
  onClose,
  onAdd,
}: AddVisitedModalProps) {
  const [title, setTitle] = useState("");
  const [notes, setNotes] = useState("");
  const [cost, setCost] = useState("");
  const [days, setDays] = useState("");
  const [image, setImage] = useState("");

  const pickImg = async () => {
    const result = await ImagePicker.launchImageLibraryAsync({
      mediaTypes: ImagePicker.MediaTypeOptions.Images,
    });
    if (!result.canceled) setImage(result.assets[0].uri);
  };

  const save = () => {
    if (!title) return;

    onAdd({
      id: Date.now().toString(),
      name: title,
      notes,
      cost,
      days,
      image,
    });

    setTitle("");
    setNotes("");
    setCost("");
    setDays("");
    setImage("");

    onClose();
  };

  return (
    <Modal visible={visible} transparent animationType="fade">
      <View style={styles.overlay}>
        <View style={styles.box}>
          <Text style={styles.title}>Add Visited Place</Text>

          <Input placeholder="Title" value={title} onChangeText={setTitle} />
          <Input placeholder="Notes" value={notes} onChangeText={setNotes} />
          <Input placeholder="Cost" value={cost} onChangeText={setCost} />
          <Input placeholder="Days" value={days} onChangeText={setDays} />

          <TouchableOpacity style={styles.imgBtn} onPress={pickImg}>
            <Text style={styles.imgText}>
              {image ? "Change Image" : "Pick an Image"}
            </Text>
          </TouchableOpacity>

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
  imgBtn: {
    backgroundColor: "#001F2D",
    padding: 12,
    borderRadius: 10,
    marginBottom: 10,
  },
  imgText: { color: "#aacdd1", textAlign: "center" },
  btn: { backgroundColor: "#00A8CC", padding: 12, borderRadius: 10 },
  btnText: { color: "white", textAlign: "center", fontSize: 16 },
  cancel: { marginTop: 10, color: "#aacdd1", textAlign: "center" },
});
