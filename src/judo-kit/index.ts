import type {
  JudoAuthorization,
  JudoConfiguration,
  JudoRecoveredTransactionResult,
  JudoResponse,
  JudoTransactionMode,
  JudoTransactionType,
} from '../types';

import { version as packageVersion } from '../../package.json';
import { DeviceEventEmitter, NativeModules, Platform } from 'react-native';

const LINKING_ERROR =
  `The package 'judokit-react-native' doesn't seem to be linked. Make sure: \n\n` +
  Platform.select({ ios: "- You have run 'pod install'\n", default: '' }) +
  '- You rebuilt the app after installing the package\n' +
  '- You are not using Expo Go\n';

const JudoKitReactNative = NativeModules.JudoKitReactNative
  ? NativeModules.JudoKitReactNative
  : new Proxy(
      {},
      {
        get() {
          throw new Error(LINKING_ERROR);
        },
      }
    );

/** Emitted by the Android module when a recovered transaction result becomes available. */
const RECOVERED_TRANSACTION_RESULT_EVENT = 'JudoKitRecoveredTransactionResult';

/**
 * A recovered result that the native module already handed out, but whose listener was removed
 * before it arrived (e.g. React StrictMode mounting, unmounting and remounting an effect). The native
 * module hands a result out only once, so it is kept here for the next listener or
 * `getRecoveredTransactionResult` call, and discarded when a new transaction starts, as native does.
 */
let unclaimedRecoveredResult: JudoRecoveredTransactionResult | null = null;

/**
 * How many recovered-result listeners are added. When a transaction starts with at least one, the
 * native module leaves its promise unsettled if Android recreates the screens while it runs, and
 * delivers the result only to the listener. Without one, the promise is settled as before, as the
 * app has no other way to learn the outcome.
 */
let recoveredResultListenerCount = 0;

/** The parameter that tells the native module which of the two the transaction gets. */
const recoveryParameters = () => ({
  recoversResultOnHostRecreation: recoveredResultListenerCount > 0,
});

/** Called by every method that starts a transaction: a recovered result is stale from then on. */
const discardUnclaimedRecoveredResult = () => {
  unclaimedRecoveredResult = null;
};

// TODO: Rename this to `JudoKit`.
export class JudoPay {
  //------------------------------------------------------------------
  // Private properties
  //------------------------------------------------------------------

  private readonly authorization: JudoAuthorization;

  //------------------------------------------------------------------
  // Public properties
  //------------------------------------------------------------------

  /**
   * This property is used to toggle the sandbox environment on and off.
   * You can use the sandbox environment to test our SDK features.
   */
  public isSandboxed = true;

  //------------------------------------------------------------------
  // Initializers
  //------------------------------------------------------------------

  /**
   * The designated initializer that is used to configure the JudoPay session, based
   * on a provided object that implements the JudoAuthorization interface.
   *
   * @param authorization - can be either a JudoBasicAuthorization (token & secret) or
   * a JudoSessionAuthorization (token & payment session) instance.
   */
  constructor(authorization: JudoAuthorization) {
    this.authorization = authorization;
  }

  //------------------------------------------------------------------
  // SDK Features
  //------------------------------------------------------------------

  /**
   * A method used to verify if ApplePay is supported for given configuration object
   *
   * This needs to be invoked before invoking ApplePay transactions.
   *
   * @returns an asynchronous boolean value that indicates if ApplePay is available.
   */
  public isApplePayAvailableWithConfiguration(
    configuration: JudoConfiguration
  ): Promise<boolean> {
    const params = this.generateJudoParameters(configuration);
    return JudoKitReactNative.isApplePayAvailableWithConfiguration(params);
  }

  /**
   * A method for invoking the Judo UI for card transactions.
   * Supported operations - payments, pre-auths, register card, save card, check card.
   *
   * @param type - a JudoTransactionType value that defines the transaction type.
   * @param configuration - a JudoConfiguration object that is used to configure/customize the payment flow.
   *
   * @returns an asynchronous JudoResponse object, containing the transaction results.
   */
  public async invokeTransaction(
    type: JudoTransactionType,
    configuration: JudoConfiguration
  ): Promise<JudoResponse> {
    const params = {
      ...this.generateTransactionTypeParameters(type, configuration),
      packageVersion,
      ...recoveryParameters(),
    };
    discardUnclaimedRecoveredResult();
    return JudoKitReactNative.invokeTransaction(params);
  }

  public async fetchTransactionDetails(
    receiptId: string
  ): Promise<JudoResponse> {
    const params = {
      authorization: this.generateAuthorizationParameters(),
      sandboxed: this.isSandboxed,
      receiptId,
      packageVersion,
    };

    return JudoKitReactNative.fetchTransactionDetails(params);
  }

  /**
   * A method for completing a payment/pre-auth transaction using a saved card token.
   *
   * @param mode - a JudoTransactionMode value that defines if the transaction is either a payment or pre-auth.
   * @param configuration - a JudoConfiguration object that is used to configure/customize the payment flow.
   * @param cardToken - the saved card token string.
   * @param securityCode - the saved card token security code.
   * @param cardholderName - the saved card token cardholder name.
   * @param cardScheme - the saved card token scheme name.
   *
   * @returns an asynchronous JudoResponse object, containing the transaction results.
   */
  public async performTokenTransaction(
    mode: JudoTransactionMode,
    configuration: JudoConfiguration,
    cardToken: string,
    securityCode: string | undefined | null,
    cardholderName: string | undefined | null,
    cardScheme: string
  ): Promise<JudoResponse> {
    const params = {
      ...this.generateTransactionModeParameters(mode, configuration),
      ...{
        cardToken,
        securityCode,
        cardholderName,
        cardScheme,
      },
      packageVersion,
      ...recoveryParameters(),
    };
    discardUnclaimedRecoveredResult();
    return JudoKitReactNative.performTokenTransaction(params);
  }

  /**
   * A method for invoking Apple Pay transactions.
   * For this transaction to work, the required JudoApplePayConfiguration parameters must be present as part of
   * the JudoConfiguration object passed to the method.
   *
   * @param mode - a JudoTransactionMode value that defines if the transaction is either a payment or pre-auth.
   * @param configuration - a JudoConfiguration object that is used to configure/customize the payment flow.
   *
   * @returns an asynchronous JudoResponse object, containing the transaction results.
   */
  public async invokeApplePay(
    mode: JudoTransactionMode,
    configuration: JudoConfiguration
  ): Promise<JudoResponse> {
    const params = {
      ...this.generateTransactionModeParameters(mode, configuration),
      packageVersion,
    };
    return JudoKitReactNative.invokeApplePay(params);
  }

  /**
   * A method for invoking Google Pay transactions.
   * For this transaction to work, the required JudoGooglePayConfiguration parameters must be present as part of
   * the JudoConfiguration object passed to the method.
   *
   * @param mode - a JudoTransactionMode value that defines if the transaction is either a payment or pre-auth.
   * @param configuration - a JudoConfiguration object that is used to configure/customize the payment flow.
   *
   * @returns an asynchronous JudoResponse object, containing the transaction results.
   */
  public async invokeGooglePay(
    mode: JudoTransactionMode,
    configuration: JudoConfiguration
  ): Promise<JudoResponse> {
    const params = {
      ...this.generateTransactionModeParameters(mode, configuration),
      packageVersion,
      ...recoveryParameters(),
    };
    discardUnclaimedRecoveredResult();
    return JudoKitReactNative.invokeGooglePay(params);
  }

  /**
   * A method for invoking the Judo wallet, allowing users to pay with their preferred payment method.
   * (Cards, Apple Pay/Google Pay)
   *
   * @param mode - a JudoTransactionMode value that defines if the transaction is either a payment or pre-auth.
   * @param configuration - a JudoConfiguration object that is used to configure/customize the payment flow.
   *
   * @returns an asynchronous JudoResponse object, containing the transaction results.
   */
  public async invokePaymentMethodScreen(
    mode: JudoTransactionMode,
    configuration: JudoConfiguration
  ): Promise<JudoResponse> {
    const params = {
      ...this.generateTransactionModeParameters(mode, configuration),
      packageVersion,
      ...recoveryParameters(),
    };
    discardUnclaimedRecoveredResult();
    return JudoKitReactNative.invokePaymentMethodScreen(params);
  }

  //------------------------------------------------------------------
  // Recovered transaction results (Android)
  //------------------------------------------------------------------

  /**
   * Returns the result of a transaction that finished after Android destroyed and recreated the
   * screens that started it (under memory pressure, with "Don't keep activities", or after killing
   * the app's process while the payment UI or a 3DS2 challenge was showing), or null if there is none.
   *
   * If a listener added with {@link addRecoveredTransactionResultListener} was in place when the
   * transaction started, its promise never settles in that case: its callbacks belong to the React
   * components that were unmounted when the screens were recreated, and the result comes only
   * through this method and the listener, so it is never handled twice. Code after the promise,
   * including `finally` blocks, doesn't run either: reset any state it would have reset (e.g. a
   * "payment in progress" flag) when you handle the recovered result. Without such a listener, the
   * promise settles as usual, and this method returns a result only after the app's process was
   * killed while the transaction ran.
   *
   * A result is returned only once, and is discarded when a new transaction starts.
   *
   * Always resolves null on iOS. Most apps should use {@link addRecoveredTransactionResultListener}.
   */
  public static getRecoveredTransactionResult(): Promise<JudoRecoveredTransactionResult | null> {
    if (Platform.OS !== 'android') {
      return Promise.resolve(null);
    }
    if (unclaimedRecoveredResult) {
      const result = unclaimedRecoveredResult;
      unclaimedRecoveredResult = null;
      return Promise.resolve(result);
    }
    return JudoKitReactNative.getRecoveredTransactionResult();
  }

  /**
   * Calls `listener` with the result of a transaction whose screens Android destroyed and recreated
   * while it ran (see {@link getRecoveredTransactionResult}): once for a result already waiting when
   * the listener is added, and then whenever such a result arrives.
   *
   * Add it from a screen that is mounted when the app starts (e.g. the root screen), before starting
   * transactions, and handle the result as the transaction's promise would have been handled. Use a
   * single listener: each result is delivered once. While one is added, a transaction's promise no
   * longer settles when Android recreates the screens that started it (see
   * {@link getRecoveredTransactionResult}).
   *
   * @returns an object whose `remove()` stops the listener.
   */
  public static addRecoveredTransactionResultListener(
    listener: (result: JudoRecoveredTransactionResult) => void
  ): { remove: () => void } {
    if (Platform.OS !== 'android') {
      return { remove: () => {} };
    }

    let removed = false;
    recoveredResultListenerCount += 1;
    const deliverRecoveredResult = () => {
      // Only a failure to read the result is ignored; an error thrown by `listener` is left to
      // surface as an unhandled rejection rather than being silently swallowed.
      JudoPay.getRecoveredTransactionResult()
        .then(
          (result) => result,
          () => null
        )
        .then((result) => {
          if (!result) {
            return;
          }
          if (removed) {
            // Removed while the native module was handing the result out: keep it for the
            // listeners still added, or for the next one, rather than losing it.
            unclaimedRecoveredResult = result;
            DeviceEventEmitter.emit(RECOVERED_TRANSACTION_RESULT_EVENT);
            return;
          }
          listener(result);
        });
    };

    const subscription = DeviceEventEmitter.addListener(
      RECOVERED_TRANSACTION_RESULT_EVENT,
      deliverRecoveredResult
    );
    deliverRecoveredResult();

    return {
      remove: () => {
        if (removed) {
          return;
        }
        removed = true;
        recoveredResultListenerCount -= 1;
        subscription.remove();
      },
    };
  }

  //------------------------------------------------------------------
  // Private helper methods
  //------------------------------------------------------------------

  private readonly generateJudoParameters = (
    configuration: JudoConfiguration
  ): Record<string, any> => {
    return {
      authorization: this.generateAuthorizationParameters(),
      sandboxed: this.isSandboxed,
      configuration: configuration,
    };
  };

  private readonly generateTransactionTypeParameters = (
    type: JudoTransactionType,
    configuration: JudoConfiguration
  ): Record<string, any> => {
    return {
      authorization: this.generateAuthorizationParameters(),
      sandboxed: this.isSandboxed,
      transactionType: type,
      configuration: configuration,
    };
  };

  private readonly generateTransactionModeParameters = (
    mode: JudoTransactionMode,
    configuration: JudoConfiguration
  ): Record<string, any> => {
    return {
      authorization: this.generateAuthorizationParameters(),
      sandboxed: this.isSandboxed,
      transactionMode: mode,
      configuration: configuration,
    };
  };

  private readonly generateAuthorizationParameters = (): Record<
    string,
    any
  > => {
    if (this.authorization.secret) {
      return {
        token: this.authorization.token,
        secret: this.authorization.secret,
      };
    }

    return {
      token: this.authorization.token,
      paymentSession: this.authorization.paymentSession,
    };
  };
}
