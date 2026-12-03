import { DeviceEventEmitter, Platform } from 'react-native';

import JudoKitReactNative, {
  mockResponse,
} from '../__mocks__/native-module.mock';
import configuration from '../__mocks__/defaults.mock';
import JudoPay from '../';
import { JudoTransactionType } from '../types';

const RECOVERED_TRANSACTION_RESULT_EVENT = 'JudoKitRecoveredTransactionResult';

const flushPromises = () => new Promise((resolve) => setImmediate(resolve));

afterEach(async () => {
  // Takes any result a test left unclaimed on the JS side, so it can't reach the next test.
  await JudoPay.getRecoveredTransactionResult();
  jest.restoreAllMocks();
  JudoKitReactNative.getRecoveredTransactionResult.mockReset();
  JudoKitReactNative.getRecoveredTransactionResult.mockImplementation(() =>
    Promise.resolve(null)
  );
});

describe('on Android', () => {
  beforeEach(() => {
    jest.replaceProperty(Platform, 'OS', 'android');
  });

  test('getRecoveredTransactionResult returns what the native module recovered', async () => {
    JudoKitReactNative.getRecoveredTransactionResult.mockResolvedValueOnce({
      response: mockResponse,
    });

    await expect(JudoPay.getRecoveredTransactionResult()).resolves.toEqual({
      response: mockResponse,
    });
  });

  test('the listener gets a result that was already waiting when it was added', async () => {
    JudoKitReactNative.getRecoveredTransactionResult.mockResolvedValueOnce({
      response: mockResponse,
    });
    const listener = jest.fn();

    const subscription =
      JudoPay.addRecoveredTransactionResultListener(listener);
    await flushPromises();

    expect(listener).toHaveBeenCalledTimes(1);
    expect(listener).toHaveBeenCalledWith({ response: mockResponse });
    subscription.remove();
  });

  test('the listener gets a result that arrives later, and nothing when there is none', async () => {
    const listener = jest.fn();
    const subscription =
      JudoPay.addRecoveredTransactionResultListener(listener);
    await flushPromises();
    expect(listener).not.toHaveBeenCalled();

    const error = { code: 'JUDO_ERROR', message: 'Transaction declined' };
    JudoKitReactNative.getRecoveredTransactionResult.mockResolvedValueOnce({
      error,
    });
    DeviceEventEmitter.emit(RECOVERED_TRANSACTION_RESULT_EVENT);
    await flushPromises();

    expect(listener).toHaveBeenCalledTimes(1);
    expect(listener).toHaveBeenCalledWith({ error });
    subscription.remove();
  });

  test('a removed listener gets no more results', async () => {
    const listener = jest.fn();
    const subscription =
      JudoPay.addRecoveredTransactionResultListener(listener);
    await flushPromises();
    subscription.remove();

    JudoKitReactNative.getRecoveredTransactionResult.mockResolvedValueOnce({
      response: mockResponse,
    });
    DeviceEventEmitter.emit(RECOVERED_TRANSACTION_RESULT_EVENT);
    await flushPromises();

    expect(listener).not.toHaveBeenCalled();
  });

  describe('recoversResultOnHostRecreation', () => {
    const judo = () => new JudoPay({ token: 'token', secret: 'secret' });
    const lastParams = (mock: jest.Mock) =>
      mock.mock.calls[mock.mock.calls.length - 1][0];

    test('is false when no listener is added, so the promise settles as before', async () => {
      await judo().invokeTransaction(
        JudoTransactionType.Payment,
        configuration
      );

      expect(
        lastParams(JudoKitReactNative.invokeTransaction)
          .recoversResultOnHostRecreation
      ).toBe(false);
    });

    test('is true for every transaction method while a listener is added', async () => {
      const subscription = JudoPay.addRecoveredTransactionResultListener(
        jest.fn()
      );
      const mode = 0;

      await judo().invokeTransaction(
        JudoTransactionType.Payment,
        configuration
      );
      await judo().performTokenTransaction(
        mode,
        configuration,
        'token',
        '123',
        'name',
        'visa'
      );
      await judo().invokeGooglePay(mode, configuration);
      await judo().invokePaymentMethodScreen(mode, configuration);

      for (const method of [
        JudoKitReactNative.invokeTransaction,
        JudoKitReactNative.performTokenTransaction,
        JudoKitReactNative.invokeGooglePay,
        JudoKitReactNative.invokePaymentMethodScreen,
      ]) {
        expect(lastParams(method).recoversResultOnHostRecreation).toBe(true);
      }
      subscription.remove();
    });

    test('goes back to false once every listener is removed, even if removed twice', async () => {
      const first = JudoPay.addRecoveredTransactionResultListener(jest.fn());
      const second = JudoPay.addRecoveredTransactionResultListener(jest.fn());
      first.remove();
      first.remove();

      await judo().invokeTransaction(
        JudoTransactionType.Payment,
        configuration
      );
      expect(
        lastParams(JudoKitReactNative.invokeTransaction)
          .recoversResultOnHostRecreation
      ).toBe(true);

      second.remove();
      await judo().invokeTransaction(
        JudoTransactionType.Payment,
        configuration
      );
      expect(
        lastParams(JudoKitReactNative.invokeTransaction)
          .recoversResultOnHostRecreation
      ).toBe(false);
    });
  });

  describe('a listener removed while the native module hands a result out', () => {
    // The native module hands a result out once, then clears it.
    const recoverOnce = () =>
      JudoKitReactNative.getRecoveredTransactionResult
        .mockResolvedValueOnce({ response: mockResponse })
        .mockResolvedValue(null);

    test('passes the result to a listener added right after (React StrictMode)', async () => {
      recoverOnce();
      const listener = jest.fn();

      JudoPay.addRecoveredTransactionResultListener(listener).remove();
      const subscription =
        JudoPay.addRecoveredTransactionResultListener(listener);
      await flushPromises();

      expect(listener).toHaveBeenCalledTimes(1);
      expect(listener).toHaveBeenCalledWith({ response: mockResponse });
      subscription.remove();
    });

    test('keeps the result for a listener added later, and delivers it once', async () => {
      recoverOnce();
      const removedListener = jest.fn();
      JudoPay.addRecoveredTransactionResultListener(removedListener).remove();
      await flushPromises();

      const listener = jest.fn();
      const subscription =
        JudoPay.addRecoveredTransactionResultListener(listener);
      await flushPromises();
      DeviceEventEmitter.emit(RECOVERED_TRANSACTION_RESULT_EVENT);
      await flushPromises();

      expect(removedListener).not.toHaveBeenCalled();
      expect(listener).toHaveBeenCalledTimes(1);
      expect(listener).toHaveBeenCalledWith({ response: mockResponse });
      subscription.remove();
    });

    test('keeps the result for getRecoveredTransactionResult', async () => {
      recoverOnce();
      JudoPay.addRecoveredTransactionResultListener(jest.fn()).remove();
      await flushPromises();

      await expect(JudoPay.getRecoveredTransactionResult()).resolves.toEqual({
        response: mockResponse,
      });
      await expect(JudoPay.getRecoveredTransactionResult()).resolves.toBeNull();
    });

    test('discards the kept result when a new transaction starts', async () => {
      recoverOnce();
      JudoPay.addRecoveredTransactionResultListener(jest.fn()).remove();
      await flushPromises();

      await new JudoPay({ token: 'token', secret: 'secret' }).invokeTransaction(
        JudoTransactionType.Payment,
        configuration
      );

      await expect(JudoPay.getRecoveredTransactionResult()).resolves.toBeNull();
    });
  });
});

describe('on iOS', () => {
  beforeEach(() => {
    jest.replaceProperty(Platform, 'OS', 'ios');
  });

  test('there is never a recovered result, and the native module is not called', async () => {
    const listener = jest.fn();

    await expect(JudoPay.getRecoveredTransactionResult()).resolves.toBeNull();
    JudoPay.addRecoveredTransactionResultListener(listener).remove();
    await flushPromises();

    expect(listener).not.toHaveBeenCalled();
    expect(
      JudoKitReactNative.getRecoveredTransactionResult
    ).not.toHaveBeenCalled();
  });
});
