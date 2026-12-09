import { derived } from 'svelte/store';
import { settings } from '$lib/stores/app';
import russian from './ru.json';

export const t = derived(settings, ({language}) =>
  text => language === 'ru' ? russian[text] ?? text : text);

export const palettes = {
  lilac: {name: 'Lilac', primary: '#d3baff', onPrimary: '#38146b', container: '#553385', surface: '#17121e', card: '#302739'},
  mint: {name: 'Mint', primary: '#8be2c5', onPrimary: '#00382b', container: '#225546', surface: '#101a17', card: '#243730'},
  blue: {name: 'Blue', primary: '#a8ceff', onPrimary: '#033257', container: '#324f70', surface: '#111821', card: '#263344'}
};
export const palette = derived(settings, ({accent}) => palettes[accent] ?? palettes.lilac);
