package com.example.businessos.ui.warm

import com.example.businessos.data.model.JobStage
import com.example.businessos.ui.util.AppLanguageManager.tr

/**
 * The same stored stages read differently in the two businesses:
 * a garage books, inspects and repairs; a leather shop receives an order, gets materials, cuts, stitches and finishes.
 */
fun stageLabel(stage: JobStage, isGarage: Boolean): String = if (isGarage) when (stage) {
    JobStage.INTAKE -> tr("Booked", "Imepokelewa")
    JobStage.DIAGNOSIS -> tr("Inspection", "Ukaguzi")
    JobStage.PARTS_ASSIGNED -> tr("Parts", "Vipuri")
    JobStage.AWAITING_APPROVAL -> tr("Approval", "Idhini")
    JobStage.IN_PROGRESS -> tr("Repairing", "Inatengenezwa")
    JobStage.COMPLETED -> tr("Ready", "Tayari")
    JobStage.INVOICED -> tr("Invoiced", "Imeandikiwa ankara")
    JobStage.CANCELLED -> tr("Cancelled", "Imeghairiwa")
} else when (stage) {
    JobStage.INTAKE -> tr("Order received", "Oda imepokelewa")
    JobStage.DIAGNOSIS -> tr("Materials", "Malighafi")
    JobStage.PARTS_ASSIGNED -> tr("Cutting", "Kukata")
    JobStage.AWAITING_APPROVAL -> tr("Stitching", "Kushona")
    JobStage.IN_PROGRESS -> tr("Finishing", "Kumalizia")
    JobStage.COMPLETED -> tr("Ready", "Tayari")
    JobStage.INVOICED -> tr("Delivered", "Imekabidhiwa")
    JobStage.CANCELLED -> tr("Cancelled", "Imeghairiwa")
}
