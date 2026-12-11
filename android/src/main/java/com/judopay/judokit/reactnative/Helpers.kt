package com.judopay.judokit.reactnative

import android.os.Build
import android.os.Bundle
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ReadableArray
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.bridge.WritableMap
import com.judopay.judo3ds2.customization.ButtonCustomization
import com.judopay.judo3ds2.customization.LabelCustomization
import com.judopay.judo3ds2.customization.TextBoxCustomization
import com.judopay.judo3ds2.customization.ToolbarCustomization
import com.judopay.judo3ds2.customization.UiCustomization
import com.judopay.judokit.android.Judo
import com.judopay.judokit.android.api.model.Authorization
import com.judopay.judokit.android.api.model.BasicAuthorization
import com.judopay.judokit.android.api.model.PaymentSessionAuthorization
import com.judopay.judokit.android.api.model.request.Address
import com.judopay.judokit.android.api.model.response.CardToken
import com.judopay.judokit.android.model.Amount
import com.judopay.judokit.android.model.CardNetwork
import com.judopay.judokit.android.model.ChallengeRequestIndicator
import com.judopay.judokit.android.model.Currency
import com.judopay.judokit.android.model.GooglePayConfiguration
import com.judopay.judokit.android.model.JudoResult
import com.judopay.judokit.android.model.NetworkTimeout
import com.judopay.judokit.android.model.PaymentMethod
import com.judopay.judokit.android.model.PaymentWidgetType
import com.judopay.judokit.android.model.PrimaryAccountDetails
import com.judopay.judokit.android.model.RecommendationConfiguration
import com.judopay.judokit.android.model.Reference
import com.judopay.judokit.android.model.ScaExemption
import com.judopay.judokit.android.model.SubProductInfo
import com.judopay.judokit.android.model.UiConfiguration
import com.judopay.judokit.android.model.googlepay.GooglePayAddressFormat
import com.judopay.judokit.android.model.googlepay.GooglePayBillingAddressParameters
import com.judopay.judokit.android.model.googlepay.GooglePayCheckoutOption
import com.judopay.judokit.android.model.googlepay.GooglePayDeferredParameters
import com.judopay.judokit.android.model.googlepay.GooglePayDisplayItem
import com.judopay.judokit.android.model.googlepay.GooglePayDisplayItemStatus
import com.judopay.judokit.android.model.googlepay.GooglePayDisplayItemType
import com.judopay.judokit.android.model.googlepay.GooglePayEnvironment
import com.judopay.judokit.android.model.googlepay.GooglePayIntroductoryPeriodInfo
import com.judopay.judokit.android.model.googlepay.GooglePayPriceStatus
import com.judopay.judokit.android.model.googlepay.GooglePayRecurrencePeriod
import com.judopay.judokit.android.model.googlepay.GooglePayRecurrencePeriodItem
import com.judopay.judokit.android.model.googlepay.GooglePayRecurringParameters
import com.judopay.judokit.android.model.googlepay.GooglePayShippingAddressParameters
import com.judopay.judokit.android.model.isTokenPayment
import com.judopay.judokit.android.model.typeId

// For consistency with:
// https://github.com/Judopay/JudoKit-iOS/blob/master/Source/Models/Response/JPResponse.m#L36
private const val TRANSACTION_TYPE_PAYMENT = "payment"
private const val TRANSACTION_TYPE_PRE_AUTH = "preauth"
private const val TRANSACTION_TYPE_SAVE_CARD = "save"
private const val TRANSACTION_TYPE_CHECK_CARD = "checkcard"

// For consistency with:
// https://github.com/Judopay/JudoKit-iOS/blob/master/Source/Models/Transaction/JPTransactionType.h#L30
private enum class TransactionType(
  val value: Int,
  val typeAsStrings: List<String>? = null,
) {
  PAYMENT(1, listOf(TRANSACTION_TYPE_PAYMENT)),
  PRE_AUTH(2, listOf(TRANSACTION_TYPE_PRE_AUTH)),
  CHECK_CARD(4, listOf(TRANSACTION_TYPE_CHECK_CARD)),
  SAVE_CARD(5, listOf(TRANSACTION_TYPE_SAVE_CARD)),
  UNKNOWN(-1),
}

// For consistency with:
// https://github.com/Judopay/JudoKit-iOS/blob/master/Source/Models/Response/JPResponse.m#L32
private const val STATUS_DECLINED = "declined"
private const val STATUS_SUCCESS = "success"
private const val STATUS_ERROR = "error"

// For consistency with:
// https://github.com/Judopay/JudoKit-iOS/blob/abd34bbfe4784fb5f074ed30f93d6743ba295622/Source/Models/Transaction/JPTransactionResult.h#L27
private enum class TransactionResult(
  val value: Int,
  val status: String? = null,
) {
  ERROR(0, STATUS_ERROR),
  SUCCESS(1, STATUS_SUCCESS),
  DECLINED(2, STATUS_DECLINED),
  UNKNOWN(-1),
}

internal fun getTransactionConfiguration(options: ReadableMap): Judo {
  val widgetType = getTransactionTypeWidget(options)
  return getJudoConfiguration(widgetType, options)
}

internal fun getTokenTransactionConfiguration(options: ReadableMap): Judo {
  val widgetType = getTokenTransactionModeWidgetType(options)
  return getJudoConfiguration(widgetType, options)
}

internal fun getGoogleTransactionConfiguration(options: ReadableMap): Judo {
  val type =
    when (options.transactionMode) {
      0 -> PaymentWidgetType.GOOGLE_PAY
      else -> PaymentWidgetType.PRE_AUTH_GOOGLE_PAY
    }
  return getJudoConfiguration(type, options)
}

internal fun getPaymentMethodsConfiguration(options: ReadableMap): Judo {
  val type =
    when (options.transactionMode) {
      0 -> PaymentWidgetType.PAYMENT_METHODS
      1 -> PaymentWidgetType.PRE_AUTH_PAYMENT_METHODS
      2 -> PaymentWidgetType.SERVER_TO_SERVER_PAYMENT_METHODS
      else -> PaymentWidgetType.PAYMENT_METHODS
    }
  return getJudoConfiguration(type, options)
}

internal fun getMappedType(type: String?): Int {
  val typeInLowercase = type?.lowercase()
  val typeValue =
    TransactionType.entries.firstOrNull {
      it.typeAsStrings?.contains(typeInLowercase) ?: false
    }

  return typeValue?.value ?: TransactionType.UNKNOWN.value
}

// consistent with:
// https://github.com/Judopay/JudoKit-iOS/blob/master/Source/Models/Response/JPResponse.m#L125
internal fun getMappedResult(result: String?): Int {
  val resultInLowercase = result?.lowercase()
  val resultValue = TransactionResult.entries.firstOrNull { it.status == resultInLowercase }

  return resultValue?.value ?: TransactionResult.UNKNOWN.value
}

internal fun getMappedResult(result: JudoResult?): WritableMap {
  val map = Arguments.createMap()
  map.putString("receiptId", result?.receiptId)
  map.putString("yourPaymentReference", result?.yourPaymentReference)
  map.putInt("type", getMappedType(result?.type))
  map.putString("createdAt", result?.createdAt.toString())
  map.putInt("result", getMappedResult(result?.result))
  map.putString("message", result?.message)
  map.putString("judoId", result?.judoId)
  map.putString("merchantName", result?.merchantName)
  map.putString("emailAddress", result?.emailAddress)
  map.putString("appearsOnStatementAs", result?.appearsOnStatementAs)
  map.putString("originalAmount", result?.originalAmount.toString())
  map.putString("netAmount", result?.netAmount.toString())
  map.putString("amount", result?.amount.toString())
  map.putString("currency", result?.currency)

  result?.cardDetails?.let { map.putMap("cardDetails", it.toWritableMap()) }

  val consumerMap = Arguments.createMap()
  consumerMap.putString("consumerReference", result?.consumer?.yourConsumerReference)

  map.putMap("consumerResponse", consumerMap)

  result?.networkTokenisationDetails?.let { map.putMap("networkTokenisationDetails", it.toWritableMap()) }
  result?.threeDSecure?.let { map.putMap("threeDSecure", it.toWritableMap()) }

  return map
}

internal fun getJudoConfigurationForApiService(options: ReadableMap): Judo {
  val authorization = getAuthorization(options)

  val amount =
    Amount
      .Builder()
      .setAmount("0.00")
      .setCurrency(Currency.GBP)
      .build()

  val reference = Reference.Builder().setConsumerReference("reference").build()

  return Judo
    .Builder(PaymentWidgetType.CARD_PAYMENT)
    .setIsSandboxed(options.isSandboxed)
    .setJudoId("000000")
    .setAuthorization(authorization)
    .setAmount(amount)
    .setReference(reference)
    .setSubProductInfo(getSubProductInfo(options))
    .build()
}

internal fun getJudoConfiguration(
  type: PaymentWidgetType,
  options: ReadableMap,
): Judo {
  val authorization = getAuthorization(options)
  val amount = getAmount(options)
  val reference = getReference(options)
  val cardNetworks = getCardNetworks(options)
  val paymentMethods = getPaymentMethods(options)
  val uiConfiguration = getUIConfiguration(options)
  val primaryAccountDetails = getPrimaryAccountDetails(options)
  val googlePayConfiguration = getGooglePayConfiguration(options)
  val timeouts = getNetworkTimeout(options)
  val challengeRequestIndicator = getChallengeRequestIndicator(options)
  val scaExemption = getScaExemption(options)
  val address = getAddress(options)

  val builder =
    Judo
      .Builder(type)
      .setAuthorization(authorization)
      .setIsSandboxed(options.isSandboxed)
      .setJudoId(options.judoId)
      .setAmount(amount)
      .setReference(reference)
      .setSupportedCardNetworks(cardNetworks)
      .setPaymentMethods(paymentMethods)
      .setPrimaryAccountDetails(primaryAccountDetails)
      .setGooglePayConfiguration(googlePayConfiguration)
      .setInitialRecurringPayment(options.isInitialRecurringPayment)
      .setDelayedAuthorisation(options.isDelayedAuthorisation)
      .setAllowIncrement(options.isAllowIncrement)
      .setNetworkTimeout(timeouts)
      .setChallengeRequestIndicator(challengeRequestIndicator)
      .setScaExemption(scaExemption)
      .setMobileNumber(options.mobileNumber)
      .setEmailAddress(options.emailAddress)
      .setThreeDSTwoMaxTimeout(options.threeDSTwoMaxTimeout)
      .setThreeDSTwoMessageVersion(options.threeDSTwoMessageVersion)
      .setPhoneCountryCode(options.phoneCountryCode)
      .setAddress(address)
      .setSubProductInfo(getSubProductInfo(options))

  if (uiConfiguration != null) {
    builder.setUiConfiguration(uiConfiguration)
  }

  if (type.isTokenPayment) {
    val cardHolderName = options.cardholderName?.ifBlank { null }
    val securityCode = options.securityCode?.ifBlank { null }
    val cardType = options.cardType
    val cardToken = options.cardToken

    val token =
      CardToken(
        token = cardToken,
        type = cardType.typeId,
        cardHolderName = cardHolderName,
      )

    builder.setCardToken(token)
    builder.setCardSecurityCode(securityCode)
  }

  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
    builder.setRecommendationConfiguration(getRecommendationConfiguration(options))
  }

  return builder.build()
}

internal fun getRecommendationConfiguration(options: ReadableMap): RecommendationConfiguration? =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1 &&
    options.recommendationConfiguration != null
  ) {
    RecommendationConfiguration
      .Builder()
      .setUrl(options.recommendationURL)
      .setRsaPublicKey(options.recommendationRSAPublicKey)
      .setTimeout(options.recommendationTimeout)
      .setShouldHaltTransactionInCaseOfAnyError(options.haltTransactionInCaseOfAnyError)
      .build()
  } else {
    null
  }

internal fun getAddress(options: ReadableMap): Address? {
  if (options.cardAddress != null) {
    return Address
      .Builder()
      .setLine1(options.cardAddressLine1)
      .setLine2(options.cardAddressLine2)
      .setLine3(options.cardAddressLine3)
      .setTown(options.cardAddressTown)
      .setPostCode(options.cardAddressPostCode)
      .setCountryCode(options.cardAddressCountryCode)
      .setAdministrativeDivision(options.cardAddressState)
      .build()
  }
  return null
}

internal fun getNetworkTimeout(options: ReadableMap): NetworkTimeout? {
  val networkTimeout = options.networkTimeout
  if (networkTimeout != null) {
    return NetworkTimeout
      .Builder()
      .setConnectTimeout(options.networkConnectTimeout)
      .setReadTimeout(options.networkReadTimeout)
      .setWriteTimeout(options.networkWriteTimeout)
      .build()
  }
  return null
}

internal fun getChallengeRequestIndicator(options: ReadableMap): ChallengeRequestIndicator? =
  ChallengeRequestIndicator.entries.firstOrNull {
    it.value == options.challengeRequestIndicator
  }

internal fun getScaExemption(options: ReadableMap): ScaExemption? = ScaExemption.entries.firstOrNull { it.value == options.scaExemption }

internal fun getAuthorization(options: ReadableMap): Authorization {
  val token = options.token

  options.secret?.let { secret ->
    return BasicAuthorization
      .Builder()
      .setApiToken(token)
      .setApiSecret(secret)
      .build()
  }

  options.paymentSession?.let { paymentSession ->
    return PaymentSessionAuthorization
      .Builder()
      .setApiToken(token)
      .setPaymentSession(paymentSession)
      .build()
  }

  throw IllegalArgumentException("No secret or payment session in the authorization")
}

internal fun getTransactionTypeWidget(options: ReadableMap) =
  when (options.getInt("transactionType")) {
    1 -> PaymentWidgetType.CARD_PAYMENT
    2 -> PaymentWidgetType.PRE_AUTH
    4 -> PaymentWidgetType.CHECK_CARD
    5 -> PaymentWidgetType.CREATE_CARD_TOKEN
    else -> throw IllegalArgumentException("Unknown transaction type")
  }

internal fun getTokenTransactionModeWidgetType(options: ReadableMap) =
  when (options.getInt("transactionMode")) {
    1 -> PaymentWidgetType.TOKEN_PRE_AUTH
    else -> PaymentWidgetType.TOKEN_PAYMENT
  }

internal fun getAmount(options: ReadableMap): Amount {
  val currency =
    when (val currencyValue = options.currencyValue) {
      null -> Currency.GBP
      else -> Currency.valueOf(currencyValue)
    }
  return Amount
    .Builder()
    .setAmount(options.amountValue)
    .setCurrency(currency)
    .build()
}

internal fun getSubProductInfo(options: ReadableMap): SubProductInfo {
  val version = options.packageVersion ?: ""
  return SubProductInfo.ReactNative(version)
}

internal fun getReference(options: ReadableMap): Reference {
  var builder =
    Reference
      .Builder()
      .setConsumerReference(options.consumerReference)
      .setPaymentReference(options.paymentReference)

  val metadataMap = options.metadata
  metadataMap?.let {
    val bundle = Bundle()
    metadataMap.toHashMap().forEach { bundle.putString(it.key, it.value.toString()) }
    builder = builder.setMetaData(bundle)
  }

  return builder.build()
}

internal fun getCardNetworks(options: ReadableMap): Array<CardNetwork>? {
  val cardVisa = 1
  val cardMastercard = 1 shl 1
  val cardMaestro = 1 shl 2
  val cardAmex = 1 shl 3
  val cardChinaUnionPay = 1 shl 4
  val cardJcb = 1 shl 5
  val cardDiscover = 1 shl 6
  val cardDinersClub = 1 shl 7
  val cardsAll = 1 shl 8

  var supportedNetworks: MutableList<CardNetwork>? = null

  val cardValue = options.cardNetworkValue
  cardValue?.let {
    supportedNetworks = ArrayList()

    if (cardValue and cardVisa == cardVisa) {
      supportedNetworks.add(CardNetwork.VISA)
    }

    if (cardValue and cardMastercard == cardMastercard) {
      supportedNetworks.add(CardNetwork.MASTERCARD)
    }

    if (cardValue and cardMaestro == cardMaestro) {
      supportedNetworks.add(CardNetwork.MAESTRO)
    }

    if (cardValue and cardAmex == cardAmex) {
      supportedNetworks.add(CardNetwork.AMEX)
    }

    if (cardValue and cardChinaUnionPay == cardChinaUnionPay) {
      supportedNetworks.add(CardNetwork.CHINA_UNION_PAY)
    }

    if (cardValue and cardJcb == cardJcb) {
      supportedNetworks.add(CardNetwork.JCB)
    }

    if (cardValue and cardDiscover == cardDiscover) {
      supportedNetworks.add(CardNetwork.DISCOVER)
    }

    if (cardValue and cardDinersClub == cardDinersClub) {
      supportedNetworks.add(CardNetwork.DINERS_CLUB)
    }

    if (cardValue and cardsAll == cardsAll) {
      return CardNetwork.entries.toTypedArray()
    }
  }
  return supportedNetworks?.toTypedArray()
}

internal fun getPaymentMethods(options: ReadableMap): Array<PaymentMethod>? {
  var paymentMethods: ArrayList<PaymentMethod>? = null

  val cardPaymentValue = 1
  val googlePaymentValue = 1 shl 2
  val allPaymentValues = 1 shl 5

  options.paymentMethodValue?.let {
    paymentMethods = arrayListOf()

    if (it and cardPaymentValue == cardPaymentValue) {
      paymentMethods.add(PaymentMethod.CARD)
    }

    if (it and googlePaymentValue == googlePaymentValue) {
      paymentMethods.add(PaymentMethod.GOOGLE_PAY)
    }

    if (it and allPaymentValues == allPaymentValues) {
      return PaymentMethod.entries.toTypedArray()
    }
  }

  return paymentMethods?.toTypedArray()
}

internal fun getUIConfiguration(options: ReadableMap): UiConfiguration? {
  if (options.uiConfiguration == null) {
    return null
  }

  val builder =
    UiConfiguration
      .Builder()
      .setShouldAskForBillingInformation(options.shouldAskForBillingInformation)
      .setShouldAskForCardholderName(options.shouldAskForCardholderName)
      .setShouldAskForCSC(options.shouldAskForCSC)
      .setThreeDSUiCustomization(getThreeDSUiCustomization(options))

  builder.apply {
    options.isAVSEnabled?.let { setAvsEnabled(it) }
    options.shouldPaymentMethodsDisplayAmount?.let { setShouldPaymentMethodsDisplayAmount(it) }
    options.shouldPaymentButtonDisplayAmount?.let { setShouldPaymentButtonDisplayAmount(it) }
  }

  return builder.build()
}

internal fun getThreeDSUiCustomization(options: ReadableMap): UiCustomization? =
  if (options.threeDSUIConfiguration != null) {
    val uiCustomization = UiCustomization()

    options.threeDSUIToolbarCustomization?.let {
      uiCustomization.setToolbarCustomization(
        ToolbarCustomization().apply {
          setTextFontName(it.textFontName)
          setTextColor(it.textColor)
          setTextFontSize(it.textFontSize)
          setBackgroundColor(it.backgroundColor)
          setHeaderText(it.headerText)
          setButtonText(it.buttonText)
        },
      )
    }

    options.threeDSUILabelCustomization?.let {
      uiCustomization.setLabelCustomization(
        LabelCustomization().apply {
          setTextFontName(it.textFontName)
          setTextColor(it.textColor)
          setTextFontSize(it.textFontSize)
          setHeadingTextFontName(it.headingTextFontName)
          setHeadingTextColor(it.headingTextColor)
          setHeadingTextFontSize(it.headingTextFontSize)
        },
      )
    }

    options.threeDSUITextBoxCustomization?.let {
      uiCustomization.setTextBoxCustomization(
        TextBoxCustomization().apply {
          setTextFontName(it.textFontName)
          setTextColor(it.textColor)
          setTextFontSize(it.textFontSize)
          setBorderWidth(it.borderWidth)
          setBorderColor(it.borderColor)
          setCornerRadius(it.cornerRadius)
        },
      )
    }

    if (options.threeDSUIButtonCustomizations != null) {
      options.threeDSUISubmitButtonCustomization?.let {
        uiCustomization.setButtonCustomization(
          ButtonCustomization().apply {
            setTextFontName(it.textFontName)
            setTextColor(it.textColor)
            setTextFontSize(it.textFontSize)
            setBackgroundColor(it.backgroundColor)
            setCornerRadius(it.cornerRadius)
          },
          UiCustomization.ButtonType.SUBMIT,
        )
      }

      options.threeDSUINextButtonCustomization?.let {
        uiCustomization.setButtonCustomization(
          ButtonCustomization().apply {
            setTextFontName(it.textFontName)
            setTextColor(it.textColor)
            setTextFontSize(it.textFontSize)
            setBackgroundColor(it.backgroundColor)
            setCornerRadius(it.cornerRadius)
          },
          UiCustomization.ButtonType.NEXT,
        )
      }

      options.threeDSUIContinueButtonCustomization?.let {
        uiCustomization.setButtonCustomization(
          ButtonCustomization().apply {
            setTextFontName(it.textFontName)
            setTextColor(it.textColor)
            setTextFontSize(it.textFontSize)
            setBackgroundColor(it.backgroundColor)
            setCornerRadius(it.cornerRadius)
          },
          UiCustomization.ButtonType.CONTINUE,
        )
      }

      options.threeDSUICancelButtonCustomization?.let {
        uiCustomization.setButtonCustomization(
          ButtonCustomization().apply {
            setTextFontName(it.textFontName)
            setTextColor(it.textColor)
            setTextFontSize(it.textFontSize)
            setBackgroundColor(it.backgroundColor)
            setCornerRadius(it.cornerRadius)
          },
          UiCustomization.ButtonType.CANCEL,
        )
      }

      options.threeDSUIResendButtonCustomization?.let {
        uiCustomization.setButtonCustomization(
          ButtonCustomization().apply {
            setTextFontName(it.textFontName)
            setTextColor(it.textColor)
            setTextFontSize(it.textFontSize)
            setBackgroundColor(it.backgroundColor)
            setCornerRadius(it.cornerRadius)
          },
          UiCustomization.ButtonType.RESEND,
        )
      }
    }

    uiCustomization
  } else {
    null
  }

internal fun getPrimaryAccountDetails(options: ReadableMap): PrimaryAccountDetails? =
  if (options.primaryAccountDetails != null) {
    PrimaryAccountDetails
      .Builder()
      .setName(options.name)
      .setAccountNumber(options.accountNumber)
      .setDateOfBirth(options.dateOfBirth)
      .setPostCode(options.postCode)
      .build()
  } else {
    null
  }

internal fun getGooglePayConfiguration(options: ReadableMap): GooglePayConfiguration? {
  val environment =
    when (options.environmentValue) {
      0 -> GooglePayEnvironment.TEST
      else -> GooglePayEnvironment.PRODUCTION
    }

  val checkoutOption =
    when (options.checkoutOption) {
      0 -> GooglePayCheckoutOption.DEFAULT
      1 -> GooglePayCheckoutOption.COMPLETE_IMMEDIATE_PURCHASE
      else -> null
    }

  val billingParameters = getBillingParameters(options)
  val shippingParameters = getShippingParameters(options)

  return if (options.googlePayConfiguration != null) {
    GooglePayConfiguration
      .Builder()
      .setEnvironment(environment)
      .setMerchantName(options.merchantName)
      .setTransactionCountryCode(options.countryCode)
      .setTransactionId(options.transactionId)
      .setTotalPriceStatus(options.totalPriceStatus.toGooglePayPriceStatus())
      .setTotalPriceLabel(options.totalPriceLabel)
      .setCheckoutOption(checkoutOption)
      .setIsEmailRequired(options.isEmailRequired)
      .setIsBillingAddressRequired(options.isBillingAddressRequired)
      .setBillingAddressParameters(billingParameters)
      .setIsShippingAddressRequired(options.isShippingAddressRequired)
      .setShippingAddressParameters(shippingParameters)
      .setAllowPrepaidCards(options.allowPrepaidCards)
      .setAllowCreditCards(options.allowCreditCards)
      .setDeferredParameters(getDeferredParameters(options.deferredParameters))
      .setRecurringParameters(getRecurringParameters(options.recurringParameters))
      .build()
  } else {
    null
  }
}

internal fun getBillingParameters(options: ReadableMap): GooglePayBillingAddressParameters {
  val addressFormat =
    when (options.addressFormat) {
      0 -> GooglePayAddressFormat.MIN
      else -> GooglePayAddressFormat.FULL
    }
  return GooglePayBillingAddressParameters(
    addressFormat,
    options.isBillingPhoneNumberRequired,
  )
}

internal fun getShippingParameters(options: ReadableMap): GooglePayShippingAddressParameters {
  var allowedCountryCodes: Array<String>? = null
  val allowedCountryArray = options.allowedCountryCodeList

  allowedCountryArray?.let {
    val countryList = allowedCountryArray.toArrayList().mapNotNull { it as String }
    allowedCountryCodes = countryList.toTypedArray()
  }

  return GooglePayShippingAddressParameters(
    allowedCountryCodes,
    options.isShippingPhoneNumberRequired,
  )
}

private fun Int?.toGooglePayPriceStatus(): GooglePayPriceStatus? =
  when (this) {
    0 -> GooglePayPriceStatus.FINAL
    1 -> GooglePayPriceStatus.ESTIMATED
    2 -> GooglePayPriceStatus.NOT_CURRENTLY_KNOWN
    else -> null
  }

private fun Int?.toGooglePayDisplayItemType(): GooglePayDisplayItemType? =
  when (this) {
    0 -> GooglePayDisplayItemType.DISCOUNT
    1 -> GooglePayDisplayItemType.LINE_ITEM
    2 -> GooglePayDisplayItemType.SHIPPING_OPTION
    3 -> GooglePayDisplayItemType.SUBTOTAL
    4 -> GooglePayDisplayItemType.TAX
    else -> null
  }

private fun Int?.toGooglePayDisplayItemStatus(): GooglePayDisplayItemStatus? =
  when (this) {
    0 -> GooglePayDisplayItemStatus.FINAL
    1 -> GooglePayDisplayItemStatus.PENDING
    else -> null
  }

private fun Int?.toGooglePayRecurrencePeriod(): GooglePayRecurrencePeriod? =
  when (this) {
    0 -> GooglePayRecurrencePeriod.YEAR
    1 -> GooglePayRecurrencePeriod.MONTH
    2 -> GooglePayRecurrencePeriod.WEEK
    3 -> GooglePayRecurrencePeriod.DAY
    else -> null
  }

private fun getDisplayItems(array: ReadableArray?): List<GooglePayDisplayItem>? {
  if (array == null || array.size() == 0) {
    return null
  }

  return (0 until array.size())
    .mapNotNull { index ->
      val item = array.getMap(index) ?: return@mapNotNull null
      val label = item.getOptionalString("label") ?: return@mapNotNull null
      val price = item.getOptionalString("price") ?: return@mapNotNull null
      val type = item.getOptionalInt("type").toGooglePayDisplayItemType() ?: return@mapNotNull null
      GooglePayDisplayItem(
        label = label,
        type = type,
        price = price,
        status = item.getOptionalInt("status").toGooglePayDisplayItemStatus(),
      )
    }.takeIf { it.isNotEmpty() }
}

private fun getDeferredParameters(parameters: ReadableMap?): GooglePayDeferredParameters? {
  if (parameters == null) {
    return null
  }

  val immediateTotalPrice = parameters.getOptionalString("immediateTotalPrice") ?: return null
  val billingDateTime = parameters.getOptionalString("billingDateTime") ?: return null
  val label = parameters.getOptionalString("label") ?: return null
  val priceStatus = parameters.getOptionalInt("priceStatus").toGooglePayPriceStatus() ?: return null

  return GooglePayDeferredParameters(
    immediateTotalPrice = immediateTotalPrice,
    billingDateTime = billingDateTime,
    priceStatus = priceStatus,
    price = parameters.getOptionalString("price"),
    label = label,
    immediateDisplayItems = getDisplayItems(parameters.getOptionalArray("immediateDisplayItems")),
    displayItems = getDisplayItems(parameters.getOptionalArray("displayItems")),
    managementUrl = parameters.getOptionalString("managementUrl"),
    billingAgreement = parameters.getOptionalString("billingAgreement"),
  )
}

private fun getRecurrencePeriodItem(item: ReadableMap): GooglePayRecurrencePeriodItem? {
  val label = item.getOptionalString("label") ?: return null
  val priceStatus = item.getOptionalInt("priceStatus").toGooglePayPriceStatus() ?: return null
  val recurrencePeriod = item.getOptionalInt("recurrencePeriod").toGooglePayRecurrencePeriod() ?: return null
  val recurrencePeriodCount = item.getOptionalInt("recurrencePeriodCount") ?: return null

  return GooglePayRecurrencePeriodItem(
    billingInitialDateTime = item.getOptionalString("billingInitialDateTime"),
    billingFinalDateTime = item.getOptionalString("billingFinalDateTime"),
    label = label,
    price = item.getOptionalString("price"),
    priceStatus = priceStatus,
    displayItems = getDisplayItems(item.getOptionalArray("displayItems")),
    recurrencePeriod = recurrencePeriod,
    recurrencePeriodCount = recurrencePeriodCount,
  )
}

private fun getIntroductoryPeriodInfo(info: ReadableMap?): GooglePayIntroductoryPeriodInfo? {
  if (info == null) {
    return null
  }

  val introductoryPeriodEndDateTime = info.getOptionalString("introductoryPeriodEndDateTime") ?: return null
  val label = info.getOptionalString("label") ?: return null
  val totalPrice = info.getOptionalString("totalPrice") ?: return null

  return GooglePayIntroductoryPeriodInfo(
    introductoryPeriodStartDateTime = info.getOptionalString("introductoryPeriodStartDateTime"),
    introductoryPeriodEndDateTime = introductoryPeriodEndDateTime,
    label = label,
    totalPrice = totalPrice,
    displayItems = getDisplayItems(info.getOptionalArray("displayItems")),
  )
}

private fun getRecurringParameters(parameters: ReadableMap?): GooglePayRecurringParameters? {
  if (parameters == null) {
    return null
  }

  val immediateTotalPrice = parameters.getOptionalString("immediateTotalPrice") ?: return null
  val recurrenceItemsArray = parameters.getOptionalArray("recurrenceItems") ?: return null
  val recurrenceItems =
    (0 until recurrenceItemsArray.size())
      .mapNotNull { index ->
        recurrenceItemsArray.getMap(index)?.let { getRecurrencePeriodItem(it) }
      }

  if (recurrenceItems.isEmpty()) {
    return null
  }

  return GooglePayRecurringParameters(
    immediateTotalPrice = immediateTotalPrice,
    recurrenceItems = recurrenceItems,
    introductoryPeriodInfo = getIntroductoryPeriodInfo(parameters.getOptionalMap("introductoryPeriodInfo")),
    immediateDisplayItems = getDisplayItems(parameters.getOptionalArray("immediateDisplayItems")),
    managementUrl = parameters.getOptionalString("managementUrl"),
    billingAgreement = parameters.getOptionalString("billingAgreement"),
  )
}
