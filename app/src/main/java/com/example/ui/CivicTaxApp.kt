package com.example.ui

import kotlinx.coroutines.flow.map
import android.app.Application
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.model.InvoiceEntity
import com.example.data.model.OfficerProfile
import com.example.data.repository.QrLookupResult
import com.example.data.repository.TaxCollectionRepository
import com.example.ui.components.LoadingStateBox
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CollectionHandoverScreen
import com.example.ui.screens.CreateInvoiceScreen
import com.example.ui.screens.CreateTaxpayerScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DirectPaymentScreen
import com.example.ui.screens.InvoicesScreen
import com.example.ui.screens.QrScannerDialog
import com.example.ui.screens.ReceiptDetailScreen
import com.example.ui.screens.ReceiptsScreen
import com.example.ui.screens.RecordPaymentSheet
import com.example.ui.screens.TaxScheduleBottomSheet
import com.example.ui.screens.TaxpayerDetailScreen
import com.example.ui.screens.TaxpayerSearchScreen
import com.example.ui.theme.CivicTheme
import com.example.ui.viewmodel.FieldCollectionViewModel
import com.example.ui.screens.DevicePairingScreen
import com.example.ui.viewmodel.SessionUiState
import com.example.ui.viewmodel.SessionViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.Formatters
import kotlinx.coroutines.launch

object CivicRoutes {
    const val DASHBOARD = "dashboard"
    const val TAXPAYERS = "taxpayers"
    const val CREATE_TAXPAYER = "create_taxpayer"
    const val TAXPAYER_DETAIL = "taxpayer_detail/{taxpayerId}"
    const val INVOICES = "invoices"
    const val CREATE_INVOICE = "create_invoice?taxpayerId={taxpayerId}"
    const val DIRECT_PAYMENT = "direct_payment?taxpayerId={taxpayerId}"
    const val RECEIPTS = "receipts"
    const val RECEIPT_DETAIL = "receipt_detail/{paymentId}"
    const val HANDOVER = "handover"

    fun taxpayerDetail(taxpayerId: String) = "taxpayer_detail/$taxpayerId"
    fun createInvoice(taxpayerId: String? = null) =
        if (taxpayerId.isNullOrBlank()) "create_invoice" else "create_invoice?taxpayerId=$taxpayerId"
    fun directPayment(taxpayerId: String? = null) =
        if (taxpayerId.isNullOrBlank()) "direct_payment" else "direct_payment?taxpayerId=$taxpayerId"
    fun receiptDetail(paymentId: String) = "receipt_detail/$paymentId"
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val topDestinations = listOf(
    TopLevelDestination(CivicRoutes.DASHBOARD, "Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    TopLevelDestination(CivicRoutes.TAXPAYERS, "Taxpayers", Icons.Filled.People, Icons.Outlined.People),
    TopLevelDestination(CivicRoutes.INVOICES, "Invoices", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
    TopLevelDestination(CivicRoutes.RECEIPTS, "Receipts", Icons.Filled.Verified, Icons.Outlined.Verified)
)

@Composable
fun CivicTaxApp() {
    val context = LocalContext.current
    val sessionViewModel: SessionViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                SessionViewModel(TaxCollectionRepository(app))
            }
        }
    )

    val sessionState by sessionViewModel.sessionState.collectAsStateWithLifecycle()
    val offlineFieldMode by sessionViewModel.offlineFieldMode.collectAsStateWithLifecycle()
    val authError by sessionViewModel.authError.collectAsStateWithLifecycle()
    val isSigningIn by sessionViewModel.isSigningIn.collectAsStateWithLifecycle()

    when (val state = sessionState) {
        is SessionUiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                LoadingStateBox("Initializing Hoima City Tax Management...")
            }
        }
        is SessionUiState.Unauthenticated -> {
            AuthScreen(
                isSigningIn = isSigningIn,
                authError = authError,
                onSignInWithCredentials = sessionViewModel::signInWithCredentials,
                onClearError = sessionViewModel::clearAuthError
            )
        }
        is SessionUiState.Authenticated -> {
            key(state.officer.id) {
                if (com.example.data.remote.ApiClient.isConfigured) {
                    val gateContext = LocalContext.current
                    val repo = remember { TaxCollectionRepository(gateContext.applicationContext as Application) }
                    // Picks up a system lock or ended session within a minute while online.
                    LaunchedEffect(Unit) {
                        while (true) {
                            repo.checkAccess()
                            kotlinx.coroutines.delay(60_000)
                        }
                    }
                    val deviceFlow = remember { repo.deviceId(state.officer).map { it.orEmpty() } }
                    val device by deviceFlow.collectAsStateWithLifecycle(initialValue = null)
                    if (device == "") {
                        DevicePairingScreen(repo, state.officer, sessionViewModel::signOut)
                    } else if (device != null) {
                AuthenticatedOfficerShell(
                    officer = state.officer,
                    isOfflineMode = offlineFieldMode,
                    onToggleOfflineMode = sessionViewModel::setOfflineFieldMode,
                    onSignOut = sessionViewModel::signOut
                )
                    }
                } else {
                AuthenticatedOfficerShell(
                    officer = state.officer,
                    isOfflineMode = offlineFieldMode,
                    onToggleOfflineMode = sessionViewModel::setOfflineFieldMode,
                    onSignOut = sessionViewModel::signOut
                )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedOfficerShell(
    officer: OfficerProfile,
    isOfflineMode: Boolean,
    onToggleOfflineMode: (Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    val vm: FieldCollectionViewModel = viewModel(
        key = officer.id,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                FieldCollectionViewModel(TaxCollectionRepository(app), officer)
            }
        }
    )

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: CivicRoutes.DASHBOARD
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val dashboardState by vm.dashboardState.collectAsStateWithLifecycle()
    val taxpayersState by vm.taxpayersState.collectAsStateWithLifecycle()
    val filteredTaxpayersState by vm.filteredTaxpayersState.collectAsStateWithLifecycle()
    val invoicesState by vm.invoicesState.collectAsStateWithLifecycle()
    val paymentsState by vm.paymentsState.collectAsStateWithLifecycle()
    val handoversState by vm.handoversState.collectAsStateWithLifecycle()
    val taxTypes by vm.taxTypes.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val actionMessage by vm.actionMessage.collectAsStateWithLifecycle()
    val isSyncing by vm.isSyncing.collectAsStateWithLifecycle()

    var showQrScanner by remember { mutableStateOf(false) }
    var qrError by remember { mutableStateOf<String?>(null) }
    var paymentTargetInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }
    var showTaxRatesSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearActionMessage()
    }

    val isTopLevelRoute = currentRoute in topDestinations.map { it.route }
    val topBarTitle = when {
        currentRoute == CivicRoutes.DASHBOARD -> "Hoima City Tax"
        currentRoute == CivicRoutes.TAXPAYERS -> "Find Taxpayer"
        currentRoute == CivicRoutes.CREATE_TAXPAYER -> "Register Taxpayer"
        currentRoute.startsWith("taxpayer_detail") -> "Taxpayer Profile"
        currentRoute == CivicRoutes.INVOICES -> "Invoices"
        currentRoute.startsWith("create_invoice") -> "Create Invoice"
        currentRoute.startsWith("direct_payment") -> "Direct Payment"
        currentRoute == CivicRoutes.RECEIPTS -> "Official Receipts"
        currentRoute.startsWith("receipt_detail") -> "Official Receipt"
        currentRoute == CivicRoutes.HANDOVER -> "Collection Handover"
        else -> "Hoima City Tax"
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (showQrScanner) {
        QrScannerDialog(
            errorMessage = qrError,
            onDismiss = {
                showQrScanner = false
                qrError = null
            },
            onCodeDetected = { payload ->
                scope.launch {
                    when (val res = vm.lookupByQr(payload)) {
                        is QrLookupResult.Found -> {
                            qrError = null
                            showQrScanner = false
                            navController.navigate(CivicRoutes.taxpayerDetail(res.taxpayer.id))
                        }
                        is QrLookupResult.AccessDenied -> {
                            qrError = "Access restricted: Taxpayer belongs to ${res.restrictedZone}. Your credentials are scoped to ${officer.assignedZone}."
                        }
                        is QrLookupResult.NotFound -> {
                            qrError = "No taxpayer record matched QR payload \"$payload\"."
                        }
                    }
                }
            }
        )
    }

    val invoiceForPayment = paymentTargetInvoice
    if (invoiceForPayment != null) {
        RecordPaymentSheet(
            invoice = invoiceForPayment,
            officer = officer,
            authorityConfig = vm.authorityConfig,
            isOfflineMode = isOfflineMode,
            onDismiss = { paymentTargetInvoice = null },
            onSubmitPayment = vm::recordPayment,
            onPaymentConfirmed = { payment ->
                paymentTargetInvoice = null
                navController.navigate(CivicRoutes.receiptDetail(payment.id))
            }
        )
    }

    if (showTaxRatesSheet) {
        TaxScheduleBottomSheet(
            officer = officer,
            authorityConfig = vm.authorityConfig,
            taxTypes = taxTypes,
            onAttemptRestrictedAction = {
                vm.notifyReadOnlyRateRule()
            },
            onDismiss = { showTaxRatesSheet = false }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isTopLevelRoute) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_brand_mark),
                                        contentDescription = "Tax Management Logo",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Column {
                                    Text(
                                        text = topBarTitle,
                                        style = MaterialTheme.typography.titleLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isTopLevelRoute) {
                                        Text(
                                            text = "${officer.badgeNumber} · ${officer.assignedZone}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        },
                        navigationIcon = {
                            if (!isTopLevelRoute) {
                                IconButton(
                                    onClick = { navController.popBackStack() },
                                    modifier = Modifier.testTag("top_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Navigate back"
                                    )
                                }
                            }
                        },
                        actions = {
                            FilterChip(
                                selected = isOfflineMode,
                                onClick = { onToggleOfflineMode(!isOfflineMode) },
                                label = {
                                    Text(if (isOfflineMode) "Offline" else "Online")
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isOfflineMode) Icons.Filled.CloudOff else Icons.Filled.CloudDone,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CivicTheme.colors.pendingBg,
                                    selectedLabelColor = CivicTheme.colors.pendingFg,
                                    selectedLeadingIconColor = CivicTheme.colors.pendingFg
                                ),
                                shape = RectangleShape,
                                modifier = Modifier.testTag("offline_mode_toggle")
                            )
                            Spacer(Modifier.width(4.dp))
                            Box {
                                IconButton(
                                    onClick = { showOverflowMenu = true },
                                    modifier = Modifier.testTag("officer_menu_button")
                                ) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "Officer menu")
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(officer.fullName, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    "${officer.roleTitle} (${officer.badgeNumber})",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            vm.notifyReadOnlyRoleRule()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Add New Taxpayer") },
                                        leadingIcon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            navController.navigate(CivicRoutes.CREATE_TAXPAYER)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Hand Over Day's Collection") },
                                        leadingIcon = { Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            navController.navigate(CivicRoutes.HANDOVER)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Authorized Tax Rates (Read-Only)") },
                                        leadingIcon = { Icon(Icons.Filled.Gavel, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            showTaxRatesSheet = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Sign Out") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onSignOut()
                                        }
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            },
            bottomBar = {
                if (!useNavRail && isTopLevelRoute) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            topDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && isTopLevelRoute) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        topDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = CivicRoutes.DASHBOARD,
                    enterTransition = { fadeIn(animationSpec = tween(180)) },
                    exitTransition = { fadeOut(animationSpec = tween(140)) },
                    modifier = Modifier.weight(1f)
                ) {
                    composable(CivicRoutes.DASHBOARD) {
                        DashboardScreen(
                            officer = officer,
                            authorityConfig = vm.authorityConfig,
                            dashboardState = dashboardState,
                            isOfflineMode = isOfflineMode,
                            isSyncing = isSyncing,
                            onSyncNow = { vm.syncPendingPayments(isOfflineMode) },
                            onFindTaxpayer = { navigateTopLevel(CivicRoutes.TAXPAYERS) },
                            onAddTaxpayer = { navController.navigate(CivicRoutes.CREATE_TAXPAYER) },
                            onScanQr = {
                                qrError = null
                                showQrScanner = true
                            },
                            onDirectPay = { navController.navigate(CivicRoutes.directPayment()) },
                            onCreateInvoice = { navController.navigate(CivicRoutes.createInvoice()) },
                            onViewTaxRates = { showTaxRatesSheet = true },
                            onOpenInvoicesTab = { navigateTopLevel(CivicRoutes.INVOICES) },
                            onHandOverCollection = { navController.navigate(CivicRoutes.HANDOVER) }
                        )
                    }

                    composable(CivicRoutes.TAXPAYERS) {
                        TaxpayerSearchScreen(
                            officer = officer,
                            authorityConfig = vm.authorityConfig,
                            searchQuery = searchQuery,
                            taxpayersState = filteredTaxpayersState,
                            invoicesState = invoicesState,
                            onSearchQueryChange = vm::updateSearchQuery,
                            onOpenQrScanner = {
                                qrError = null
                                showQrScanner = true
                            },
                            onAddTaxpayer = { navController.navigate(CivicRoutes.CREATE_TAXPAYER) },
                            onSelectTaxpayer = { tpId ->
                                navController.navigate(CivicRoutes.taxpayerDetail(tpId))
                            }
                        )
                    }

                    composable(CivicRoutes.CREATE_TAXPAYER) {
                        CreateTaxpayerScreen(
                            officer = officer,
                            onSubmitTaxpayer = vm::registerTaxpayer,
                            onTaxpayerCreated = { created ->
                                navController.navigate(CivicRoutes.taxpayerDetail(created.id)) {
                                    popUpTo(CivicRoutes.CREATE_TAXPAYER) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(
                        route = CivicRoutes.TAXPAYER_DETAIL,
                        arguments = listOf(navArgument("taxpayerId") { type = NavType.StringType })
                    ) { entry ->
                        val tpId = entry.arguments?.getString("taxpayerId").orEmpty()
                        val taxpayer by vm.observeTaxpayer(tpId).collectAsStateWithLifecycle(initialValue = null)
                        val tpInvoices by vm.observeInvoicesForTaxpayer(tpId).collectAsStateWithLifecycle(initialValue = emptyList())
                        val tpPayments by vm.observePaymentsForTaxpayer(tpId).collectAsStateWithLifecycle(initialValue = emptyList())

                        TaxpayerDetailScreen(
                            taxpayer = taxpayer,
                            invoices = tpInvoices,
                            payments = tpPayments,
                            authorityConfig = vm.authorityConfig,
                            onCreateInvoiceForTaxpayer = { id ->
                                navController.navigate(CivicRoutes.createInvoice(id))
                            },
                            onDirectPayForTaxpayer = { id ->
                                navController.navigate(CivicRoutes.directPayment(id))
                            },
                            onRecordPayment = { inv -> paymentTargetInvoice = inv },
                            onOpenReceipt = { payId ->
                                navController.navigate(CivicRoutes.receiptDetail(payId))
                            }
                        )
                    }

                    composable(CivicRoutes.INVOICES) {
                        InvoicesScreen(
                            authorityConfig = vm.authorityConfig,
                            invoicesState = invoicesState,
                            onCreateInvoice = { navController.navigate(CivicRoutes.createInvoice()) },
                            onDirectPay = { navController.navigate(CivicRoutes.directPayment()) },
                            onViewTaxRates = { showTaxRatesSheet = true },
                            onOpenTaxpayer = { tpId -> navController.navigate(CivicRoutes.taxpayerDetail(tpId)) },
                            onRecordPayment = { inv -> paymentTargetInvoice = inv }
                        )
                    }

                    composable(
                        route = CivicRoutes.CREATE_INVOICE,
                        arguments = listOf(
                            navArgument("taxpayerId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { entry ->
                        val preselectedTpId = entry.arguments?.getString("taxpayerId")
                        val taxpayers = (taxpayersState as? UiState.Success)?.data.orEmpty()
                        CreateInvoiceScreen(
                            preselectedTaxpayerId = preselectedTpId,
                            taxpayers = taxpayers,
                            taxTypes = taxTypes,
                            authorityConfig = vm.authorityConfig,
                            onSubmitInvoice = vm::createInvoice,
                            onInvoiceCreated = { inv ->
                                navController.navigate(CivicRoutes.taxpayerDetail(inv.taxpayerId)) {
                                    popUpTo(CivicRoutes.DASHBOARD)
                                }
                            }
                        )
                    }

                    composable(
                        route = CivicRoutes.DIRECT_PAYMENT,
                        arguments = listOf(
                            navArgument("taxpayerId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { entry ->
                        val preselectedTpId = entry.arguments?.getString("taxpayerId")
                        val taxpayers = (taxpayersState as? UiState.Success)?.data.orEmpty()
                        val allInvoices = (invoicesState as? UiState.Success)?.data.orEmpty()
                        DirectPaymentScreen(
                            preselectedTaxpayerId = preselectedTpId,
                            officer = officer,
                            taxpayers = taxpayers,
                            taxTypes = taxTypes,
                            allInvoices = allInvoices,
                            authorityConfig = vm.authorityConfig,
                            isOfflineMode = isOfflineMode,
                            onSubmitDirectPayment = vm::recordDirectPaymentBeforeInvoice,
                            onDirectPaymentConfirmed = { outcome ->
                                navController.navigate(CivicRoutes.receiptDetail(outcome.primaryReceipt.id)) {
                                    popUpTo(CivicRoutes.DASHBOARD)
                                }
                            }
                        )
                    }

                    composable(CivicRoutes.RECEIPTS) {
                        val todayPendingCount = remember(paymentsState, officer.id) {
                            val list = (paymentsState as? UiState.Success)?.data.orEmpty()
                            list.count {
                                it.officerId == officer.id &&
                                    it.handoverId == null &&
                                    Formatters.isSameLocalDay(it.collectedAtMillis)
                            }
                        }
                        ReceiptsScreen(
                            authorityConfig = vm.authorityConfig,
                            paymentsState = paymentsState,
                            todayPendingHandoverCount = todayPendingCount,
                            onOpenHandover = { navController.navigate(CivicRoutes.HANDOVER) },
                            onOpenReceipt = { payId ->
                                navController.navigate(CivicRoutes.receiptDetail(payId))
                            }
                        )
                    }

                    composable(
                        route = CivicRoutes.RECEIPT_DETAIL,
                        arguments = listOf(navArgument("paymentId") { type = NavType.StringType })
                    ) { entry ->
                        val payId = entry.arguments?.getString("paymentId").orEmpty()
                        val payment by vm.observeReceipt(payId).collectAsStateWithLifecycle(initialValue = null)
                        val tpId = payment?.taxpayerId.orEmpty()
                        val invId = payment?.invoiceId.orEmpty()
                        val taxpayer by vm.observeTaxpayer(tpId).collectAsStateWithLifecycle(initialValue = null)
                        val invoice by vm.observeInvoice(invId).collectAsStateWithLifecycle(initialValue = null)

                        ReceiptDetailScreen(
                            payment = payment,
                            taxpayer = taxpayer,
                            invoice = invoice,
                            authorityConfig = vm.authorityConfig,
                            onFeedbackMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }

                    composable(CivicRoutes.HANDOVER) {
                        val todayUnsettled = remember(paymentsState, officer.id) {
                            val list = (paymentsState as? UiState.Success)?.data.orEmpty()
                            list.filter {
                                it.officerId == officer.id &&
                                    it.handoverId == null &&
                                    Formatters.isSameLocalDay(it.collectedAtMillis)
                            }
                        }
                        CollectionHandoverScreen(
                            officer = officer,
                            authorityConfig = vm.authorityConfig,
                            todayPendingPayments = todayUnsettled,
                            handoversState = handoversState,
                            isOfflineMode = isOfflineMode,
                            onSubmitHandover = vm::submitCollectionHandover,
                            onFeedbackMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                }
            }
        }
    }
}
