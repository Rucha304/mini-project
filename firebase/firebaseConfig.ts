// firebaseConfig.ts
import { initializeApp } from "firebase/app";
import { getAuth } from "firebase/auth";

// Your web app's Firebase configuration
const firebaseConfig = {
  apiKey: "AIzaSyAhGhREtAhBy0S9-EborBMXnD8kRnKlCLU",
  authDomain: "tripmapper-8def5.firebaseapp.com",
  projectId: "tripmapper-8def5",
  storageBucket: "tripmapper-8def5.firebasestorage.app",
  messagingSenderId: "558741357066",
  appId: "1:558741357066:web:65ee29ee3a1f093e3995f3"
};

// Initialize Firebase
const app = initializeApp(firebaseConfig);

// EXPORT auth correctly
export const auth = getAuth(app);
