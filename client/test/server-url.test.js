import { describe, expect, it } from 'vitest';
import { resolveServerUrl } from '../src/services/server-url.js';

describe('resolveServerUrl', () => {
  it('uses wss on the same host and port for an https page', () => {
    expect(resolveServerUrl({ protocol: 'https:', host: 'caro.example.com' })).toBe('wss://caro.example.com/ratel');
    expect(resolveServerUrl({ protocol: 'https:', host: 'caro.example.com:8443' })).toBe('wss://caro.example.com:8443/ratel');
  });

  it('uses ws on the same host and port for an http page, localhost included', () => {
    expect(resolveServerUrl({ protocol: 'http:', host: 'localhost:5173' })).toBe('ws://localhost:5173/ratel');
    expect(resolveServerUrl({ protocol: 'http:', host: 'caro.example.com' })).toBe('ws://caro.example.com/ratel');
  });

  it('prefers the build-time URL, and ignores an empty one', () => {
    const page = { protocol: 'https:', host: 'caro.example.com' };
    expect(resolveServerUrl(page, 'wss://game.example.com/ratel')).toBe('wss://game.example.com/ratel');
    expect(resolveServerUrl(page, '')).toBe('wss://caro.example.com/ratel');
  });
});
