package com.github.chriskn.jarlens.testdata

import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.DataFormatter
import java.util.Locale

private val formatter = DataFormatter(Locale.US)

/** What Excel shows in the cell: "1" for a whole number, "0.500" for a ratio, "" for an empty cell. */
fun Cell?.shown(): String = if (this == null) "" else formatter.formatCellValue(this)
