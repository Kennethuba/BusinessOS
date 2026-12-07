package com.example.businessos

import android.app.Application
import com.example.businessos.data.local.AppDatabase
import com.example.businessos.data.repository.AuthRepository
import com.example.businessos.data.repository.BusinessOsRepository
import com.example.businessos.data.security.AppLock
import com.example.businessos.data.security.PrefsSessionStore
import com.example.businessos.ui.ViewModelFactory

class BusinessOsApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        installCrashLogger()
    }

    /** Saves the last crash to a file so it can be read later, then lets Android handle it as usual. */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                java.io.File(filesDir, "last_crash.txt").writeText(
                    "${java.util.Date()}\nThread: ${thread.name}\n${android.util.Log.getStackTraceString(error)}"
                )
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, error)
        }
    }

    val database: AppDatabase by lazy {
        AppDatabase.getInstance(this)
    }

    val appLock: AppLock by lazy { AppLock(this) }

    val authRepository: AuthRepository by lazy {
        AuthRepository(
            database = database,
            sessionStore = PrefsSessionStore(this),
            userDao = database.userDao(),
            businessDao = database.businessDao(),
            businessMemberDao = database.businessMemberDao()
        )
    }

    val businessOsRepository: BusinessOsRepository by lazy {
        BusinessOsRepository(
            database = database,
            authRepository = authRepository,
            businessDao = database.businessDao(),
            businessMemberDao = database.businessMemberDao(),
            userDao = database.userDao(),
            itemDao = database.itemDao(),
            saleDao = database.saleDao(),
            saleItemDao = database.saleItemDao(),
            stockMovementDao = database.stockMovementDao(),
            documentCounterDao = database.documentCounterDao(),
            customerDao = database.customerDao(),
            jobCardDao = database.jobCardDao(),
            jobPartDao = database.jobPartDao(),
            jobStageTransitionDao = database.jobStageTransitionDao(),
            auditLogDao = database.auditLogDao(),
            expenseDao = database.expenseDao(),
            accountDao = database.accountDao(),
            journalEntryDao = database.journalEntryDao(),
            journalLineDao = database.journalLineDao(),
            invoiceDao = database.invoiceDao(),
            invoiceItemDao = database.invoiceItemDao(),
            supplierDao = database.supplierDao(),
            paymentDao = database.paymentDao(),
            wagePaymentDao = database.wagePaymentDao(),
            layawayDao = database.layawayDao()
        )
    }

    val viewModelFactory: ViewModelFactory by lazy {
        ViewModelFactory(
            authRepository = authRepository,
            businessRepository = businessOsRepository,
            assistantProvider = {
                com.example.businessos.assistant.AssistantViewModel(
                    com.example.businessos.assistant.ClaudeApiBackend(assistantKeys),
                    assistantKeys,
                    com.example.businessos.assistant.AssistantTools(database, businessOsRepository)
                )
            }
        )
    }

    val assistantKeys: com.example.businessos.assistant.AssistantKeyStore by lazy {
        com.example.businessos.assistant.AssistantKeyStore(this)
    }
}
