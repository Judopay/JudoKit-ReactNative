import { JudoResponse } from 'judokit-react-native';

/**
 * Where the last transaction was started from. On Android, a transaction's result can arrive after
 * the app's screens were destroyed and recreated (low memory, "Don't keep activities"); the app then
 * restarts on the Home screen, which gets the result as a recovered result and uses this to show it
 * where the transaction's own screen would have.
 */
export enum TransactionOrigin {
  /** "Tokenize a new card" on the Token Payments screen. */
  TOKENIZE_CARD = 'tokenize-card',
  /** Anything else: the result is shown on the Result screen. */
  OTHER = 'other',
}

let lastOrigin = TransactionOrigin.OTHER;

/** To be called by every screen right before it starts a transaction. */
export const setTransactionOrigin = (origin: TransactionOrigin) => {
  lastOrigin = origin;
};

/**
 * Returns where the last transaction was started from, and forgets it. Read only when handling a
 * recovered result: the original screen's promise callbacks still run then, before the recovered
 * result is delivered, so they must not reset it.
 */
export const takeTransactionOrigin = (): TransactionOrigin => {
  const origin = lastOrigin;
  lastOrigin = TransactionOrigin.OTHER;
  return origin;
};

/** The saved card a "Tokenize a new card" result describes, as the Token Payments screen uses it. */
export interface TokenizedCard {
  token: string;
  scheme: string;
  cardholderName: string;
}

export const tokenizedCardFromResponse = (
  response: JudoResponse
): TokenizedCard => {
  const {
    cardToken = '',
    cardScheme = '',
    cardHolderName = '',
  } = response.cardDetails ?? {};

  return {
    token: cardToken,
    scheme: cardScheme,
    cardholderName: cardHolderName,
  };
};
