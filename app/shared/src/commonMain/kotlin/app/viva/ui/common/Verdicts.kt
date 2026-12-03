package app.viva.ui.common

import app.viva.model.FollowUpVerdict
import app.viva.model.Verdict
import app.viva.student.SelfEstimate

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

fun FollowUpVerdict.label(): String = when (this) {
    FollowUpVerdict.RESOLVED -> "Fixed"
    FollowUpVerdict.PARTLY_RESOLVED -> "Partly fixed"
    FollowUpVerdict.NOT_RESOLVED -> "Not fixed yet"
}

fun FollowUpVerdict.tagStyle(): TagStyle = when (this) {
    FollowUpVerdict.RESOLVED -> TagStyle.Ok
    FollowUpVerdict.PARTLY_RESOLVED -> TagStyle.Attention
    FollowUpVerdict.NOT_RESOLVED -> TagStyle.Strong
}

/** "Almost none" … "Almost all", with the range. */
fun SelfEstimate.label(): String = when (this) {
    SelfEstimate.ALMOST_NONE -> "Almost none"
    SelfEstimate.SOME -> "Some"
    SelfEstimate.ABOUT_HALF -> "About half"
    SelfEstimate.MOST -> "Most"
    SelfEstimate.ALMOST_ALL -> "Almost all"
} + " ($lowPercent–$highPercent%)"
