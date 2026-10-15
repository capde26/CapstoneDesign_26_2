import { defineConfig } from "vite";
import { resolve } from "path";

export default defineConfig({
  server: { port: 5500, strictPort: true },
  build: {
    target: "es2022",
    rollupOptions: {
      input: {
        index: resolve(__dirname, "index.html"),
        login: resolve(__dirname, "login.html"),
        signup: resolve(__dirname, "signup.html"),
        home: resolve(__dirname, "home.html"),
        folder: resolve(__dirname, "folder.html"),
      },
    },
  },
});
