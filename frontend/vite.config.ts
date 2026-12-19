import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';
// Same-origin in production via reverse proxy; dev proxy mirrors that topology.
export default defineConfig({
  plugins: [react()],
  server: { proxy: { '/api': 'http://localhost:8080', '/actuator': 'http://localhost:8080' } },
  test: { environment: 'node' },
});
