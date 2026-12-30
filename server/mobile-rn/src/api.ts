import { parse } from 'lossless-json';
import NativeLedger from '../specs/NativeLedger';

export class SignedOut extends Error {}
export class AccountConflict extends Error {}
let setupRequired: (() => void) | undefined;
export function onSetupRequired(callback?: () => void) {
  setupRequired = callback;
}
let sessionExpired: (() => void) | undefined;
export function onSessionExpired(callback?: () => void) {
  sessionExpired = callback;
}

async function request<T>(
  method: string,
  path: string,
  body?: unknown,
  csrf = '',
): Promise<T> {
  const response = await NativeLedger.request(
    method,
    path,
    body === undefined ? '' : JSON.stringify(body),
    csrf,
  );
  if (response.status === 401) {
    if (path === '/login')
      throw Error('Google sign-in was rejected. Please sign in again.');
    sessionExpired?.();
    throw new SignedOut('Please sign in to continue.');
  }
  if (response.status < 200 || response.status >= 300) {
    let message = 'AccountPal returned HTTP ' + response.status + '.';
    let code;
    try {
      const error = JSON.parse(response.text);
      message = error.message || message;
      code = error.code;
    } catch {}
    if (code === 'SETUP_REQUIRED') setupRequired?.();
    if (code === 'ACCOUNT_CONFLICT') throw new AccountConflict(message);
    throw Error(message);
  }
  // Keep BIGINT paisa exact, including transaction snapshots sent back for conflict checks.
  return response.text
    ? (parse(response.text, null, (number: string) => number) as T)
    : (undefined as T);
}
export function get<T>(path: string) {
  return request<T>('GET', path);
}
export async function save<T = void>(path: string, body?: unknown): Promise<T> {
  const { token } = await get<{ token: string }>('/csrf');
  return request<T>('POST', path, body, token);
}
export async function login() {
  const idToken = await NativeLedger.googleToken();
  await save('/login', { idToken });
}
export function pickDate(initial: string) {
  return NativeLedger.pickDate(initial);
}
