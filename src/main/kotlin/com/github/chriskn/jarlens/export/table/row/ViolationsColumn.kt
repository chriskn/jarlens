package com.github.chriskn.jarlens.export.table.row

/** Column header and description of the violation count that packages, classes and methods carry. */
internal val VIOLATIONS_COLUMN: Pair<String, String> = "Violations" to
    "Number of violations at this place, without the suppressed ones (the violation table lists them all). " +
    "A package counts every violation of its classes and methods, a class those of its methods."
