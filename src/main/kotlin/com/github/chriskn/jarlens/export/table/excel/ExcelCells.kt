package com.github.chriskn.jarlens.export.table.excel

import com.github.chriskn.jarlens.export.table.MetricText
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellStyle
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.Workbook

/**
 * Writes a value into an Excel cell as what it is, so the autofilter sorts a column by its numbers: whole numbers
 * with the format `0`, ratios rounded to three decimals with the format `0.000`, flags as booleans, text as text.
 * An undefined value (NaN, null) leaves the cell empty.
 */
internal class ExcelCells(workbook: Workbook) {
    private val integer: CellStyle = workbook.createCellStyle().apply {
        dataFormat = workbook.createDataFormat().getFormat("0")
    }
    private val decimal: CellStyle = workbook.createCellStyle().apply {
        dataFormat = workbook.createDataFormat().getFormat("0.000")
    }

    fun write(row: Row, column: Int, value: Any?) {
        val cell = row.createCell(column)
        when (value) {
            null -> Unit
            is Int, is Long, is Short, is Byte -> number(cell, (value as Number).toDouble(), integer)
            is Double -> if (!MetricText.undefined(value)) number(cell, MetricText.round(value), decimal)
            is Float -> write(row, column, value.toDouble())
            is Boolean -> cell.setCellValue(value)
            else -> cell.setCellValue(ExcelText.fit(value.toString()))
        }
    }

    private fun number(cell: Cell, value: Double, style: CellStyle) {
        cell.setCellValue(value)
        cell.cellStyle = style
    }
}
