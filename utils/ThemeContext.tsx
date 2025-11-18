import React, { createContext, useContext, useState } from "react";

export type ThemeType = "light" | "dark";

const themeColors = {
  light: {
    background: "#CAF0F8",
    card: "#ffffff",
    text: "#003049",
    title: "#005f8a",
    button: "#1E90FF",
  },

  dark: {
    background: "#001622",
    card: "#00334E",
    text: "#e6f7ff",
    title: "#87CEFA",
    button: "#00A8CC",
  },
};

type ThemeContextType = {
  theme: ThemeType;
  isDark: boolean;
  toggleTheme: () => void;
  colors: typeof themeColors.light;
};

const ThemeContext = createContext<ThemeContextType>({
  theme: "light",
  isDark: false,
  toggleTheme: () => {},
  colors: themeColors.light,
});

export function ThemeProvider({ children }: { children: React.ReactNode }) {
  const [theme, setTheme] = useState<ThemeType>("light");

  const toggleTheme = () =>
    setTheme((prev) => (prev === "light" ? "dark" : "light"));

  const isDark = theme === "dark";

  return (
    <ThemeContext.Provider
      value={{
        theme,
        isDark,
        toggleTheme,
        colors: themeColors[theme],
      }}
    >
      {children}
    </ThemeContext.Provider>
  );
}

export function useTheme() {
  return useContext(ThemeContext);
}
