package app.viva.ui.common

import app.viva.model.Verdict

fun Verdict.label(): String = when (this) {
    Verdict.COVERED -> "Covered"
    Verdict.PARTIAL -> "Partly covered"
    Verdict.MISSING -> "Missing"
    Verdict.INCORRECT -> "Not correct"
    Verdict.NEEDS_REVIEW -> "Teacher will check"
}

/** How a verdict is marked: problems stand out (black, yellow), good results stay calm (blue outline). */
fun Verdict.tagStyle(): TagStyle = when (this) {
    Verdict.COVERED -> TagStyle.Ok
    Verdict.PARTIAL -> TagStyle.Attention
    Verdict.MISSING -> TagStyle.Quiet
    Verdict.INCORRECT -> TagStyle.Strong
    Verdict.NEEDS_REVIEW -> TagStyle.Info
}
