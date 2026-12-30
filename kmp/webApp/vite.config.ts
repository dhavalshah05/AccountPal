import { defineConfig } from "vite"

// Spring builds Google's callback from the incoming Host header.
const spring = { target: "http://127.0.0.1:18082", changeOrigin: false }

export default defineConfig({
  server: {
    host: "localhost",
    port: 8080,
    strictPort: true,
    proxy: {
      "/api/mobile/": spring,
      "/oauth2/authorization/google": spring,
      "/login/oauth2/code/google": spring,
    },
  },
  // Playwright runs against preview with its own intercepted HTTP responses.
  preview: { proxy: {} },
})
