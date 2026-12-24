import { parse } from 'lossless-json';
import NativeLedger from '../specs/NativeLedger';

export class SignedOut extends Error {}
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
    try {
      message = JSON.parse(response.text).message || message;
    } catch {}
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
export async function save<T = void>(path: string, body?: unknown) {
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
