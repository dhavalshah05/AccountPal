import type { TurboModule } from 'react-native';
import { TurboModuleRegistry } from 'react-native';

export interface Spec extends TurboModule {
  getThemePreference(): string;
  setThemePreference(preference: string): void;
  inboxState(): Promise<{ waiting: number; notice: string }>;
  learning(owner: string, action: string, value: string): Promise<string>;
  googleToken(): Promise<string>;
  request(
    method: string,
    path: string,
    body: string,
    csrf: string,
  ): Promise<{ status: number; text: string }>;
  pickDate(initial: string): Promise<string>;
  shareToSplitwise(
    description: string,
    amount: string,
    date: string,
  ): Promise<boolean>;
}
export default TurboModuleRegistry.getEnforcing<Spec>('Ledger');
