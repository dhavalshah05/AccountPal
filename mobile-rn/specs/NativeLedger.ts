import type { TurboModule } from 'react-native';
import { TurboModuleRegistry } from 'react-native';

export interface Spec extends TurboModule {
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
