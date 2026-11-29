import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const backend = process.env.VITE_BACKEND_URL ?? 'http://localhost:18080';

const proxyTarget = {
  target: backend,
  changeOrigin: true,
};

export default defineConfig({
  plugins: [react()],
  server: {
    host: true,
    port: 5273,
    proxy: {
      '/api': proxyTarget,
      '/actuator': proxyTarget,
      '/swagger-ui': proxyTarget,
      '/v3/api-docs': proxyTarget,
      '/webjars': proxyTarget,
      '/ws': {
        target: backend,
        changeOrigin: true,
        ws: true,
      },
    },
  },
});
