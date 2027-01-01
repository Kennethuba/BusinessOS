package com.example.businessos.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.businessos.data.model.Money
import com.example.businessos.data.repository.AuthRepository
import com.example.businessos.data.security.AppLock
import com.example.businessos.ui.ViewModelFactory
import com.example.businessos.ui.accounting.AccountingScreen
import com.example.businessos.ui.accounting.AccountingViewModel
import com.example.businessos.ui.audit.AuditLogScreen
import com.example.businessos.ui.audit.AuditLogViewModel
import com.example.businessos.ui.auth.AuthViewModel
import com.example.businessos.ui.auth.LoginScreen
import com.example.businessos.ui.auth.SignupScreen
import com.example.businessos.ui.deni.DeniLedgerScreen
import com.example.businessos.ui.deni.DeniViewModel
import com.example.businessos.ui.garage.GarageViewModel
import com.example.businessos.ui.garage.JobCardDetailScreen
import com.example.businessos.ui.garage.JobCardListScreen
import com.example.businessos.ui.garage.VehicleHistoryScreen
import com.example.businessos.ui.home.HomeViewModel
import com.example.businessos.ui.pos.PosScreen
import com.example.businessos.ui.shell.AppShell
import com.example.businessos.ui.pos.PosViewModel
import com.example.businessos.ui.staff.StaffManagementScreen
import com.example.businessos.ui.staff.StaffViewModel
import com.example.businessos.ui.workspace.WorkspaceSwitcherScreen
import com.example.businessos.ui.workspace.WorkspaceViewModel

@Composable
fun NavGraph(
    navController: NavHostController,
    viewModelFactory: ViewModelFactory,
    authRepository: AuthRepository,
    appLock: AppLock
) {
    val session by authRepository.session.collectAsState()

    val startDestination = when {
        session == null -> Screen.Welcome.route
        session?.activeBusinessId == null -> Screen.WorkspaceSwitcher.route
        else -> Screen.BusinessHome.route
    }

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(Screen.Welcome.route) {
            com.example.businessos.ui.warm.WelcomeScreen(
                onNewUser = { navController.navigate(Screen.Signup.route) },
                onExistingUser = { navController.navigate(Screen.Login.route) }
            )
        }

        // Auth: Login
        composable(Screen.Login.route) {
            val authViewModel: AuthViewModel = viewModel(factory = viewModelFactory)
            LoginScreen(
                viewModel = authViewModel,
                onNavigateToSignup = {
                    navController.navigate(Screen.Signup.route)
                },
                onLoginSuccess = { hasBusiness ->
                    appLock.unlock()
                    if (hasBusiness) {
                        navController.navigate(Screen.BusinessHome.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    } else {
                        navController.navigate(Screen.WorkspaceSwitcher.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
            )
        }

        // Auth: Signup
        composable(Screen.Signup.route) {
            val authViewModel: AuthViewModel = viewModel(factory = viewModelFactory)
            SignupScreen(
                viewModel = authViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onSignupSuccess = {
                    appLock.unlock()
                    navController.navigate(Screen.WorkspaceSwitcher.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        // Workspace Switcher
        composable(Screen.WorkspaceSwitcher.route) {
            val workspaceViewModel: WorkspaceViewModel = viewModel(factory = viewModelFactory)
            WorkspaceSwitcherScreen(
                viewModel = workspaceViewModel,
                onAddBusiness = { navController.navigate(Screen.SetupWizard.route) },
                onWorkspaceSelected = {
                    // Clear every earlier screen, so nothing from the previous company stays on the back stack.
                    navController.navigate(Screen.BusinessHome.route) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onLogout = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.SetupWizard.route) {
            val workspaceViewModel: WorkspaceViewModel = viewModel(factory = viewModelFactory)
            com.example.businessos.ui.workspace.SetupWizardScreen(
                viewModel = workspaceViewModel,
                onCancel = { navController.popBackStack() },
                onDone = {
                    navController.navigate(Screen.BusinessHome.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        // Business Home Dashboard
        composable(Screen.BusinessHome.route) {
            val homeViewModel: HomeViewModel = viewModel(factory = viewModelFactory)
            val business by homeViewModel.currentBusiness.collectAsState()
            val signedIn by homeViewModel.session.collectAsState()
            if (signedIn?.isPracticeEnabled == true || business?.isPracticeEnabled == true) {
                val practiceViewModel: com.example.businessos.ui.practice.PracticeViewModel = viewModel(factory = viewModelFactory)
                com.example.businessos.ui.practice.PracticeShell(
                    viewModel = practiceViewModel,
                    homeViewModel = homeViewModel,
                    onSwitchCompany = { navController.navigate(Screen.WorkspaceSwitcher.route) },
                    onNavigate = { navController.navigate(it.route) }
                )
            } else AppShell(
                viewModel = homeViewModel,
                onSwitchCompany = { navController.navigate(Screen.WorkspaceSwitcher.route) },
                onNavigateToPos = { navController.navigate(Screen.Pos.route) },
                onNavigateToJobOrders = { navController.navigate(Screen.GarageJobs.route) },
                onNavigateToDeni = { navController.navigate(Screen.DeniLedger.route) },
                onNavigateToCrm = { navController.navigate(Screen.Crm.route) },
                onNavigateToAccounting = { navController.navigate(Screen.Accounting.route) },
                onNavigateToStockAudit = { navController.navigate(Screen.Stock.route) },
                onNavigateToPurchase = { navController.navigate(Screen.Purchase.route) },
                onNavigateToLayaway = { navController.navigate(Screen.Layaway.route) },
                onNavigateToVehicleHistory = { navController.navigate(Screen.VehicleHistory.route) },
                onNavigateToStaff = { navController.navigate(Screen.StaffManagement.route) },
                onNavigateToAuditLog = { navController.navigate(Screen.AuditLog.route) },
                onNavigateToManual = { navController.navigate(Screen.UserManual.route) },
                onNavigateToProfile = { navController.navigate(Screen.CompanyProfile.route) },
                onNavigateToReceipts = { navController.navigate(Screen.Receipts.route) },
                onNavigateToSecurity = { navController.navigate(Screen.Security.route) }
            )
        }

        // Module: Accounting & Cashbook (P&L, Cash-In vs Cash-Out, M-Pesa Reconciliation)
        composable(Screen.Accounting.route) {
            val accountingViewModel: AccountingViewModel = viewModel(factory = viewModelFactory)
            AccountingScreen(
                viewModel = accountingViewModel,
                onNavigateBack = { navController.popBackStack() },
                onSwitchWorkspace = { navController.navigate(Screen.WorkspaceSwitcher.route) }
            )
        }

        // Module: POS (Kariakor Stall)
        composable(Screen.Pos.route) {
            val posViewModel: PosViewModel = viewModel(factory = viewModelFactory)
            PosScreen(
                viewModel = posViewModel,
                onNavigateBack = { navController.popBackStack() },
                onSwitchWorkspace = { navController.navigate(Screen.WorkspaceSwitcher.route) }
            )
        }

        // Module: Customers (CRM)
        composable(Screen.Crm.route) {
            val crmViewModel: com.example.businessos.ui.crm.CrmViewModel = viewModel(factory = viewModelFactory)
            com.example.businessos.ui.crm.CrmScreen(viewModel = crmViewModel, onNavigateBack = { navController.popBackStack() })
        }

        // Module: Deni Ledger (Customer Credit)
        composable(Screen.DeniLedger.route) {
            val deniViewModel: DeniViewModel = viewModel(factory = viewModelFactory)
            DeniLedgerScreen(
                viewModel = deniViewModel,
                onNavigateBack = { navController.popBackStack() },
                onSwitchWorkspace = { navController.navigate(Screen.WorkspaceSwitcher.route) }
            )
        }

        // Module: Garage Job Cards
        composable(Screen.GarageJobs.route) {
            val garageViewModel: GarageViewModel = viewModel(factory = viewModelFactory)
            JobCardListScreen(
                viewModel = garageViewModel,
                onNavigateToJobDetail = { jobCardId ->
                    navController.navigate(Screen.JobDetail.createRoute(jobCardId))
                },
                onNavigateToVehicleHistory = {
                    navController.navigate(Screen.VehicleHistory.route)
                },
                onSwitchWorkspace = {
                    navController.navigate(Screen.WorkspaceSwitcher.route)
                }
            )
        }

        // Module: Job Card Detail
        composable(
            route = Screen.JobDetail.route,
            arguments = listOf(navArgument("jobCardId") { type = NavType.StringType })
        ) { backStackEntry ->
            val jobCardId = backStackEntry.arguments?.getString("jobCardId") ?: ""
            val garageViewModel: GarageViewModel = viewModel(factory = viewModelFactory)
            JobCardDetailScreen(
                jobCardId = jobCardId,
                viewModel = garageViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // Module: Vehicle History by Plate
        composable(Screen.VehicleHistory.route) {
            val garageViewModel: GarageViewModel = viewModel(factory = viewModelFactory)
            VehicleHistoryScreen(
                viewModel = garageViewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToJobDetail = { jobCardId ->
                    navController.navigate(Screen.JobDetail.createRoute(jobCardId))
                }
            )
        }

        // Management: Staff Management (Owner only)
        composable(Screen.StaffManagement.route) {
            val staffViewModel: StaffViewModel = viewModel(factory = viewModelFactory)
            StaffManagementScreen(
                viewModel = staffViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // Management: Append-Only Audit Log (Owner only)
        composable(Screen.AuditLog.route) {
            val auditLogViewModel: AuditLogViewModel = viewModel(factory = viewModelFactory)
            AuditLogScreen(
                viewModel = auditLogViewModel,
                businessName = session?.activeBusinessName,
                userRole = session?.activeRole,
                onSwitchWorkspace = { navController.navigate(Screen.WorkspaceSwitcher.route) },
                onBack = { navController.popBackStack() }
            )
        }

        // Help: User Manual
        composable(Screen.UserManual.route) {
            com.example.businessos.ui.manual.UserManualScreen(
                businessName = session?.activeBusinessName,
                onSwitchWorkspace = { navController.navigate(Screen.WorkspaceSwitcher.route) },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.CompanyProfile.route) {
            val homeViewModel: HomeViewModel = viewModel(factory = viewModelFactory)
            com.example.businessos.ui.workspace.CompanyProfileScreen(viewModel = homeViewModel, onBack = { navController.popBackStack() })
        }

        composable(Screen.Receipts.route) {
            val vm: com.example.businessos.ui.receipts.ReceiptsViewModel = viewModel(factory = viewModelFactory)
            com.example.businessos.ui.receipts.ReceiptsScreen(viewModel = vm, onBack = { navController.popBackStack() })
        }

        composable(Screen.Purchase.route) {
            val posViewModel: PosViewModel = viewModel(factory = viewModelFactory)
            com.example.businessos.ui.pos.PurchaseScreen(posViewModel) { navController.popBackStack() }
        }

        composable(Screen.Stock.route) {
            val posViewModel: PosViewModel = viewModel(factory = viewModelFactory)
            com.example.businessos.ui.pos.StockScreen(
                viewModel = posViewModel,
                onBack = { navController.popBackStack() },
                onStockCount = { navController.navigate(Screen.StockAudit.route) }
            )
        }

        // Module: Stock Take / Audit
        composable(Screen.StockAudit.route) {
            val posViewModel: PosViewModel = viewModel(factory = viewModelFactory)
            val realItems by posViewModel.items.collectAsState()
            val sizesByItem by posViewModel.itemSizes.collectAsState()
            // A sized item is counted one size at a time: each size becomes its own row (id = item|size).
            val items = realItems.flatMap { it0 ->
                val sizes = sizesByItem[it0.id].orEmpty()
                if (sizes.isEmpty()) listOf(it0)
                else sizes.map { sz -> it0.copy(id = it0.id + "|" + sz.label, name = it0.name + " (size " + sz.label + ")", stockQty = sz.stockQty) }
            }
            com.example.businessos.ui.pos.StockAuditScreen(
                items = items,
                businessName = session?.activeBusinessName,
                onSwitchWorkspace = { navController.navigate(Screen.WorkspaceSwitcher.route) },
                onNavigateBack = { navController.popBackStack() },
                onConfirmAudit = { updates ->
                    updates.forEach { (item, physical) ->
                        if (physical != item.stockQty) {
                            val parts = item.id.split("|", limit = 2)
                            posViewModel.updateStockItemCount(parts[0], physical, parts.getOrNull(1))
                        }
                    }
                }
            )
        }

        // Module: Layaway / Awali (Installment Sales)
        composable(Screen.Layaway.route) {
            val layawayViewModel: com.example.businessos.ui.pos.LayawayViewModel = viewModel(factory = viewModelFactory)
            val layaways by layawayViewModel.layaways.collectAsState()
            com.example.businessos.ui.pos.LayawayScreen(
                layaways = layaways,
                businessName = session?.activeBusinessName,
                onSwitchWorkspace = { navController.navigate(Screen.WorkspaceSwitcher.route) },
                onNavigateBack = { navController.popBackStack() },
                onCreateLayaway = { name, phone, desc, total, deposit, dueDate ->
                    layawayViewModel.createLayaway(
                        customerName = name,
                        customerPhone = phone,
                        description = desc,
                        totalAmount = Money.fromShillingsDouble(total),
                        depositPaid = Money.fromShillingsDouble(deposit),
                        dueDate = dueDate
                    )
                },
                onRecordPayment = { id, amount, method ->
                    layawayViewModel.recordPayment(id, Money.fromShillingsDouble(amount), method)
                }
            )
        }

        // Security: auto-lock timeout and change PIN
        composable(Screen.Security.route) {
            val authViewModel: AuthViewModel = viewModel(factory = viewModelFactory)
            com.example.businessos.ui.auth.SecurityScreen(
                viewModel = authViewModel,
                appLock = appLock,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
