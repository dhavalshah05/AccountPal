import type { TurboModule } from 'react-native';
import { TurboModuleRegistry } from 'react-native';

export interface Spec extends TurboModule {
  inboxState(): Promise<{ live: boolean; waiting: number; notice: string }>;
  enableSms(enabled: boolean): Promise<void>;
  googleToken(): Promise<string>;
  request(
    method: string,
    path: string,
    body: string,
    csrf: string,
  ): Promise<{ status: number; text: string }>;
  pickDate(initial: string): Promise<string>;
}
export default TurboModuleRegistry.getEnforcing<Spec>('Ledger');
