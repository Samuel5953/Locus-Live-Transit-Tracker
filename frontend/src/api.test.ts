import { beforeEach, describe, expect, it } from 'vitest';
import { clearTokens, getAccessToken, hasTokens } from './api';

describe('token storage', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('reports no session when storage is empty', () => {
    expect(hasTokens()).toBe(false);
    expect(getAccessToken()).toBeNull();
  });

  it('reads and clears stored tokens', () => {
    localStorage.setItem('smartbus.tokens', JSON.stringify({
      accessToken: 'access-token',
      refreshToken: 'refresh-token',
    }));

    expect(hasTokens()).toBe(true);
    expect(getAccessToken()).toBe('access-token');

    clearTokens();

    expect(hasTokens()).toBe(false);
    expect(getAccessToken()).toBeNull();
  });
});
