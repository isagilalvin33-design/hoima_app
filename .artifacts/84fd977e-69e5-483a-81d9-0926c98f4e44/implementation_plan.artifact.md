# Implementation Plan - Simplified Hotel, Lodge & Guest House Tax Collection for Hoima Municipality

This plan outlines modifications to streamline tax collection for hotels, lodges, and guest houses in Hoima Municipality, removing the tax type selection requirement for field revenue officers while maintaining full backend accounting and reporting integrity.

## User Review Required

> [!IMPORTANT]
> - Field officers will no longer be prompted to select a tax type (Property Tax, Business Permits, Market Fees, etc.) during payment collection.
> - The application will automatically target and associate hotel, lodge, and guest house tax categories in the background.

## Open Questions

- None. The requirements are clear: auto-assign hospitality tax category, provide quick search for Hoima hospitality businesses, show outstanding balance, accept payment amount, generate Hoima Municipality digital receipt (online/offline supported).

## Proposed Changes

### Database & Repository Layer (`com.example.data`)
- **[MODIFY]** [TaxCollectionRepository.kt](file:///C:/Users/ALVIN/Downloads/hoimanew_app-main/hoimanew_app-main/app/src/main/java/com/example/data/repository/TaxCollectionRepository.kt)
  - Add helper methods to automatically identify or resolve the Hotel/Lodge/Guest House tax category ID.
  - Streamline payment recording and invoice creation to default to the hotel/lodge tax category without requiring UI selection.

### ViewModel Layer (`com.example.ui.viewmodel`)
- **[MODIFY]** [FieldCollectionViewModel.kt](file:///C:/Users/ALVIN/Downloads/hoimanew_app-main/hoimanew_app-main/app/src/main/java/com/example/ui/viewmodel/FieldCollectionViewModel.kt)
  - Update payment processing and invoice creation actions to automatically attach the hotel/lodge tax category.
  - Expose business search and outstanding balance calculations tailored for hospitality businesses.

### UI & Screen Layer (`com.example.ui`)
- **[MODIFY]** [DashboardScreen.kt](file:///C:/Users/ALVIN/Downloads/hoimanew_app-main/hoimanew_app-main/app/src/main/java/com/example/ui/screens/DashboardScreen.kt)
  - Highlight "Hotel & Lodge Tax Collection" as a primary quick action.
- **[MODIFY]** [DirectPaymentScreen.kt](file:///C:/Users/ALVIN/Downloads/hoimanew_app-main/hoimanew_app-main/app/src/main/java/com/example/ui/screens/DirectPaymentScreen.kt) & [RecordPaymentSheet.kt](file:///C:/Users/ALVIN/Downloads/hoimanew_app-main/hoimanew_app-main/app/src/main/java/com/example/ui/screens/RecordPaymentSheet.kt)
  - Remove tax type dropdown/selection from the officer's view.
  - Display business details card, assessed tax, amount paid, outstanding balance, and simplified payment amount input.
- **[MODIFY]** [CreateInvoiceScreen.kt](file:///C:/Users/ALVIN/Downloads/hoimanew_app-main/hoimanew_app-main/app/src/main/java/com/example/ui/screens/CreateInvoiceScreen.kt) & [InvoicesScreen.kt](file:///C:/Users/ALVIN/Downloads/hoimanew_app-main/hoimanew_app-main/app/src/main/java/com/example/ui/screens/InvoicesScreen.kt)
  - Auto-select hotel/lodge tax category for hospitality invoice generation.
- **[MODIFY]** [ReceiptDetailScreen.kt](file:///C:/Users/ALVIN/Downloads/hoimanew_app-main/hoimanew_app-main/app/src/main/java/com/example/ui/screens/ReceiptDetailScreen.kt) & [ReceiptExporter.kt](file:///C:/Users/ALVIN/Downloads/hoimanew_app-main/hoimanew_app-main/app/src/main/java/com/example/util/ReceiptExporter.kt)
  - Enhance official Hoima Municipality receipt with all required fields (branding, business details, previous/remaining balance, officer info, QR code, provisional offline vs server-confirmed status).

## Verification Plan

### Automated Tests
- Run existing unit and Robolectric tests: `./gradlew testDebugUnitTest`
- Run linter and build checks: `app:assembleDebug`, `app:lintDebug`

### Manual Verification
- Verify officer can search businesses, view outstanding balances, enter payment amounts, and generate Hoima Municipality receipts without selecting tax types.
