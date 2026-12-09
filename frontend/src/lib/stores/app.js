/**
 * Application state store
 * Manages global state for packs, settings, and API availability
 */
import { writable, derived, get } from 'svelte/store';
import { apiClient } from '$lib/api/client';

// API service availability
export const backendAvailable = writable(false);
export const checkingBackend = writable(false);

// Current pack being worked on
export const currentPack = writable(null);

// Recording state
export const isRecording = writable(false);
export const currentClipIndex = writable(0);

// Settings
const defaults = {
  language: 'ru',
  accent: 'lilac',
  theme: 'light',
  soundOutsideTakes: false,
  separationMode: 'server',
  separationModel: 'htdemucs',
  enableVocalSeparation: true,
  serverUrl: 'http://localhost:8000'
};
export const settings = writable(defaults);

let generation = 0;
export async function checkServer() {
  const request = ++generation;
  const config = get(settings);
  apiClient.setBaseUrl(config.serverUrl);
  backendAvailable.set(false);
  if (config.separationMode === 'local') { checkingBackend.set(false); return; }
  checkingBackend.set(true);
  const available = await apiClient.checkHealth();
  if (generation === request) { backendAvailable.set(available); checkingBackend.set(false); }
}

// Derived store: can we use vocal separation?
export const canSeparate = derived(
  [backendAvailable, settings],
  ([$backendAvailable, $settings]) =>
    $backendAvailable && $settings.enableVocalSeparation
);

// Load settings from localStorage on init
if (typeof window !== 'undefined') {
  const stored = localStorage.getItem('dubstage-settings');
  if (stored) {
    try {
      const previous = JSON.parse(stored);
      // Earlier builds always persisted English before the language picker existed.
      settings.set({...defaults, ...previous, language: previous.accent && previous.language === 'en' ? 'en' : 'ru',
        accent: ['lilac', 'mint', 'blue'].includes(previous.accent) ? previous.accent : defaults.accent});
    } catch (e) {
      console.warn('Failed to parse stored settings:', e);
    }
  }

  // Save settings to localStorage when they change
  settings.subscribe((value) => {
    localStorage.setItem('dubstage-settings', JSON.stringify(value));
  });
}
