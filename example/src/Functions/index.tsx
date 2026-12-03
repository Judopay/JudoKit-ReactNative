import JudoPay, {
  JudoAuthorization,
  JudoConfiguration,
  JudoResponse,
  JudoTransactionMode,
  JudoTransactionType,
} from 'judokit-react-native';
import { Alert, ToastAndroid } from 'react-native';
import {
  AlertFunctionProps,
  DemoFeatureType,
  Screen,
} from '../Data/TypeDefinitions';
import _ from 'lodash';
import { ResultItem } from '../Application/ApplicationRouter/Screens/ResultScreen';
import { Snackbar } from 'react-native-snackbar';
import { DefaultTheme } from '@react-navigation/native';
import { Buffer } from 'buffer';
import { appStorage } from '../Application';
import { DEFAULT_SETTINGS_DATA, IS_ANDROID, IS_IOS } from '../Data/Constants';
import { parseSettingsImport } from '../Data/SettingsImporter';
import { importSettingsFromJson } from '../Data/SettingsImporter/settingsJsonPersistence';
import {
  setTransactionOrigin,
  TransactionOrigin,
} from '../Data/TransactionOrigin';

interface PromiseForFeature {
  featureType: DemoFeatureType;
  judo: JudoPay;
  configuration: JudoConfiguration;
}

export interface DispatchProps {
  featureType: DemoFeatureType;
  isSandboxed: boolean;
  authorization?: JudoAuthorization;
  configuration: JudoConfiguration;
  onSuccess: (response: JudoResponse) => void;
  onError: (error: Error) => void;
  onNavigate: (screen: Screen, props?: Record<string, any>) => void;
}

const promiseForFeature = ({
  featureType,
  judo,
  configuration,
}: PromiseForFeature) => {
  switch (featureType) {
    case DemoFeatureType.PAYMENT:
      return judo.invokeTransaction(JudoTransactionType.Payment, configuration);

    case DemoFeatureType.PRE_AUTH:
      return judo.invokeTransaction(JudoTransactionType.PreAuth, configuration);

    case DemoFeatureType.SAVE_CARD:
      return judo.invokeTransaction(
        JudoTransactionType.SaveCard,
        configuration
      );

    case DemoFeatureType.CHECK_CARD:
      return judo.invokeTransaction(
        JudoTransactionType.CheckCard,
        configuration
      );

    case DemoFeatureType.APPLE_PAY_PAYMENT:
      return judo.invokeApplePay(JudoTransactionMode.Payment, configuration);

    case DemoFeatureType.APPLE_PAY_PRE_AUTH:
      return judo.invokeApplePay(JudoTransactionMode.PreAuth, configuration);

    case DemoFeatureType.GOOGLE_PAY_PAYMENT:
      return judo.invokeGooglePay(JudoTransactionMode.Payment, configuration);

    case DemoFeatureType.GOOGLE_PAY_PRE_AUTH:
      return judo.invokeGooglePay(JudoTransactionMode.PreAuth, configuration);

    case DemoFeatureType.PAYMENT_METHODS:
      return judo.invokePaymentMethodScreen(
        JudoTransactionMode.Payment,
        configuration
      );

    case DemoFeatureType.PRE_AUTH_METHODS:
      return judo.invokePaymentMethodScreen(
        JudoTransactionMode.PreAuth,
        configuration
      );

    case DemoFeatureType.SERVER_TO_SERVER:
      return judo.invokePaymentMethodScreen(
        JudoTransactionMode.ServerToServer,
        configuration
      );

    default:
      return Promise.reject(
        new Error(
          `No Promise for DemoFeatureType: ${featureType} to be returned.`
        )
      );
  }
};

const screenForFeature = (featureType: DemoFeatureType) => {
  switch (featureType) {
    case DemoFeatureType.TOKEN_PAYMENTS:
      return Screen.TOKEN_PAYMENTS;

    case DemoFeatureType.NO_UI_PAYMENTS:
      return Screen.NO_UI_PAYMENTS;

    case DemoFeatureType.GET_TRANSACTION_DETAILS:
      return Screen.GET_TRANSACTION_DETAILS;

    default:
      return undefined;
  }
};

export const dispatch = ({
  featureType,
  isSandboxed,
  authorization,
  configuration,
  onError,
  onSuccess,
  onNavigate,
}: DispatchProps) => {
  const judo = new JudoPay(authorization || ({} as JudoAuthorization));
  judo.isSandboxed = isSandboxed;

  const screen = screenForFeature(featureType);

  if (screen) {
    onNavigate(screen);
    return;
  }

  setTransactionOrigin(TransactionOrigin.OTHER);
  promiseForFeature({ featureType, judo, configuration })
    .then(onSuccess)
    .catch(onError);
};

export const alert = ({
  title = 'Error',
  message,
  onPressOK,
}: AlertFunctionProps) => {
  Alert.alert(title, message, [{ text: 'OK', onPress: onPressOK }]);
};

export function transformToListOfResultItems(
  result: JudoResponse
): Array<ResultItem> {
  const mapToResultItemList = (
    objectToMap: Record<string, any>
  ): Array<ResultItem> => {
    return _.map(objectToMap, (value, key): ResultItem => {
      if (_.isPlainObject(value)) {
        return { title: key, subItems: mapToResultItemList(value) };
      } else {
        return { title: key, value: `${value}` };
      }
    });
  };

  return mapToResultItemList(result);
}

export const onErrorSnackbar = (error: Error) => {
  const { message } = error;
  Snackbar.show({
    text: message,
    duration: Snackbar.LENGTH_SHORT,
    backgroundColor: DefaultTheme.colors.notification,
  });
};

export const onSuccessSnackbar = (message: string) => {
  if (IS_ANDROID) {
    ToastAndroid.show(message, ToastAndroid.SHORT);
  }

  if (IS_IOS) {
    Snackbar.show({
      text: message,
      duration: Snackbar.LENGTH_SHORT,
      backgroundColor: DefaultTheme.colors.primary,
    });
  }
};

export const onErrorAlert = (error: Error) => {
  const { message } = error;
  alert({ message });
};

export const onError = (error: Error) => {
  const { message } = error;

  if (message.includes('cancel')) {
    // TODO: fix this
    onErrorSnackbar(error);
    return;
  }

  onErrorAlert(error);
};

export const regeneratePaymentReferenceIfNeeded = (
  configuration: JudoConfiguration
): JudoConfiguration => {
  const { reference } = configuration;
  const { paymentReference, consumerReference } = reference;
  const metadata = {
    'example-key-1': 'example-string-value',
    'example-key-2': '10',
  };

  return {
    ...configuration,
    reference: {
      paymentReference:
        !paymentReference || paymentReference.length === 0
          ? Math.random().toString(36).substring(2, 10)
          : paymentReference,
      consumerReference:
        !consumerReference || consumerReference.length === 0
          ? 'my-unique-consumer-ref'
          : consumerReference,
      metadata,
    },
  };
};

export interface MyExpectedArgs {
  customSettings?: string;
  // A settings JSON, base64 encoded, imported on top of the current settings at launch, as the
  // Import Settings screen does. Same names as in the native example apps, so UI tests can set
  // up every app the same way: an intent extra on Android
  // (`adb shell am start -n <app>/.MainActivity --es import_settings_base64 <base64 JSON>`)
  // and a launch argument on iOS (`xcrun simctl launch <device> <app> -importSettings <base64 JSON>`).
  import_settings_base64?: string;
  importSettings?: string;
}

// UI tests read the import outcome from the logs, so keep these messages in sync with the native
// example apps.
export const importSettingsFromLaunchArguments = (args: MyExpectedArgs) => {
  const encoded = args.import_settings_base64 ?? args.importSettings;
  if (!encoded) {
    return;
  }
  try {
    importSettingsFromJson(Buffer.from(encoded, 'base64').toString('utf-8'));
    console.log('SettingsImport: Settings imported');
  } catch (error) {
    console.warn(
      `SettingsImport: Settings import failed: ${
        error instanceof Error ? error.message : String(error)
      }`
    );
  }
};

export const getSettingsFromEnv = (
  args: MyExpectedArgs
): Record<string, any> | null => {
  try {
    const base64Settings = args.customSettings;
    if (base64Settings) {
      const decodedSettings = Buffer.from(base64Settings, 'base64').toString(
        'utf-8'
      );

      return {
        ...DEFAULT_SETTINGS_DATA,
        ...parseSettingsImport(decodedSettings),
      };
    }
  } catch (error) {
    console.error('Error while getting settings from environment:', error);
  }
  return null;
};

export const resetAppSettingsToDefaults = (
  defaults: Record<string, string | boolean> = DEFAULT_SETTINGS_DATA
) => {
  const { setBool, setString } = appStorage;

  // Reset all settings to their default values from defaults hashmap
  Object.entries(defaults).forEach(([key, value]) => {
    if (typeof value === 'boolean') {
      setBool(key, value);
    } else {
      setString(key, value);
    }
  });
};
