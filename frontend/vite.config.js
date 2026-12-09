import { sveltekit } from '@sveltejs/kit/vite'
import adapter from '@sveltejs/adapter-static'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [sveltekit({
    adapter: adapter({ fallback: 'index.html' }),
    files: { assets: 'public' },
    alias: { '$lib': 'src/lib' }
  })],
})
