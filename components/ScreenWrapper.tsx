import React from "react";
import { SafeAreaView, View, StyleSheet } from "react-native";

export default function ScreenWrapper({ children }) {
  return (
    <SafeAreaView style={styles.container}>
      <View style={styles.inner}>{children}</View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: "#00334E", // deep ocean
  },
  inner: {
    flex: 1,
    paddingHorizontal: 16,
    paddingVertical: 10,
  },
});
