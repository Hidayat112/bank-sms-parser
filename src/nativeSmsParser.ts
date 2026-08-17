import {NativeModules, Platform} from 'react-native';
import type {ParsedResult} from './types';

interface SmsParserModule {
  parseSms(messages: string[]): Promise<ParsedResult[]>;
}

const smsParserModule = NativeModules.SmsParser as SmsParserModule | undefined;

export async function parseSms(messages: string[]): Promise<ParsedResult[]> {
  if (Platform.OS !== 'android') {
    throw new Error('The Kotlin SMS parser is available on Android only.');
  }
  if (!smsParserModule) {
    throw new Error('SmsParser native module is not registered.');
  }
  return smsParserModule.parseSms(messages);
}
