package com.github.chriskn.jarlens.export.html

/**
 * Embedded CSS styles for HTML reports.
 * Self-contained styling ensures reports work offline without external dependencies.
 */
object ReportStyles {
    val css = """
        * { box-sizing: border-box; margin: 0; padding: 0; }
        body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
               background: #f5f7fa; color: #333; line-height: 1.6; padding: 20px; }
        .container { max-width: 95%; margin: 0 auto; }
        header { background: #2c3e50; color: white; padding: 30px; border-radius: 8px; margin-bottom: 20px; }
        h1 { font-size: 2rem; margin-bottom: 10px; }
        .summary { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 15px; margin: 20px 0; }
        .summary-card { background: white; padding: 20px; border-radius: 8px; box-shadow: 0 2px 4px rgba(0,0,0,0.1); text-align: center; }
        .summary-value { font-size: 2rem; font-weight: bold; color: #3498db; }
        .summary-label { color: #666; font-size: 0.9rem; }
        .section { background: white; padding: 20px; border-radius: 8px; box-shadow: 0 2px 4px rgba(0,0,0,0.1); margin-bottom: 20px; }
        .section h2 { color: #2c3e50; margin-bottom: 15px; padding-bottom: 10px; border-bottom: 2px solid #ecf0f1; }
        .section-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 15px; padding-bottom: 10px; border-bottom: 2px solid #ecf0f1; }
        .section-header h2 { margin: 0; padding: 0; border: none; }
        .section-actions { display: flex; gap: 0.5rem; }
        .btn-icon { background: #f8f9fa; border: 1px solid #dee2e6; border-radius: 4px; padding: 0.5rem 0.75rem; cursor: pointer; font-size: 1.2rem; line-height: 1; transition: all 0.2s; }
        .btn-icon:hover { background: #e9ecef; border-color: #adb5bd; }
        .graph-content.collapsed { display: none; }
        .cycles-content.collapsed { display: none; }
        .packages-content.collapsed { display: none; }
        .classes-content.collapsed { display: none; }
        .graph-section.fullscreen { position: fixed; top: 0; left: 0; width: 100vw; height: 100vh; z-index: 9999; margin: 0; border-radius: 0; max-width: none; display: flex; flex-direction: column; }
        .graph-section.fullscreen .graph-content { flex: 1; display: flex; flex-direction: column; overflow: hidden; }
        .graph-section.fullscreen .graph-content > div { height: 100% !important; }
        .graph-section.fullscreen .graph-controls { flex-shrink: 0; }
        .graph-section.fullscreen #dependency-graph { flex: 1; height: auto; min-height: 0; }
        .graph-section.fullscreen .graph-legend { flex-shrink: 0; }
        .graph-section.fullscreen #collapse-graph-btn { display: none; }
        .graph-section.fullscreen #graph-main-area { border-radius: 0; height: 100% !important; }
        .graph-section.fullscreen #graph-controls-sidebar { border-radius: 0; height: 100% !important; }
        table { width: 100%; border-collapse: collapse; font-size: 0.9rem; }
        th, td { padding: 8px 10px; text-align: left; border-bottom: 1px solid #ecf0f1; white-space: nowrap; }
        th { background: #f8f9fa; font-weight: 600; color: #2c3e50; }
        tr:hover { background: #f8f9fa; }
        .table-filter { display: flex; align-items: center; gap: 0.5rem; margin-bottom: 1rem; }
        .table-filter label { color: #666; font-size: 0.9rem; font-weight: 500; }
        .table-filter input[type="text"] { flex: 1; max-width: 400px; padding: 0.5rem; border: 1px solid #ddd; border-radius: 4px; font-size: 0.9rem; }
        .table-filter .btn-icon { padding: 0.5rem 0.75rem; }
        .clickable { cursor: pointer; color: #3498db; }
        .clickable:hover { text-decoration: underline; }
        .metric-high { color: #e74c3c; font-weight: bold; }
        .metric-medium { color: #f39c12; }
        .metric-low { color: #27ae60; }
        .metric-na { color: #95a5a6; font-style: italic; }
        .warning { background: #fff3cd; border-left: 4px solid #ffc107; padding: 15px; margin-bottom: 20px; border-radius: 0 8px 8px 0; }
        .warning h3 { color: #856404; margin-bottom: 10px; }
        .cycle-filter { display: flex; align-items: center; gap: 0.5rem; margin: 1rem 0; padding: 0.75rem; background: #fffbf0; border-radius: 4px; }
        .cycle-filter label { color: #856404; font-size: 0.9rem; font-weight: 500; }
        .cycle-filter input[type="text"] { flex: 1; max-width: 400px; padding: 0.5rem; border: 1px solid #f0ad4e; border-radius: 4px; font-size: 0.9rem; }
        .cycle-count { color: #9b59b6; font-weight: 600; }
        .cycles-list { max-height: 400px; overflow-y: auto; border: 1px solid #ffe082; border-radius: 4px; background: white; padding: 0.5rem; }
        .cycle-item { padding: 8px 12px; background: #fff8e1; margin: 5px 0; border-radius: 4px; font-family: monospace; transition: background 0.2s; }
        .cycle-item:hover { background: #fff3cd; }
        .cycle-number { color: #f57f17; font-weight: 600; margin-right: 0.5rem; }
        .hidden { display: none; }
        .page-hidden { display: none !important; }
        .graph-section { margin-bottom: 2rem; }
        .graph-controls { display: grid; grid-template-columns: auto 1fr; gap: 0.75rem 1.5rem; margin-bottom: 1rem; padding: 0.75rem; background: #f8f9fa; border-radius: 8px; align-items: center; }
        .btn-back { padding: 0.5rem 1rem; background: #3498db; color: white; border: none; border-radius: 4px; cursor: pointer; font-size: 0.9rem; grid-column: 1; }
        .btn-back:hover { background: #2980b9; }
        .view-indicator { font-weight: 600; color: #2c3e50; grid-column: 1; }
        .controls-row { grid-column: 2; display: flex; align-items: center; gap: 1.5rem; flex-wrap: wrap; }
        .filter-control { display: flex; align-items: center; gap: 0.5rem; }
        .filter-control label { color: #666; font-size: 0.9rem; white-space: nowrap; }
        .btn { background: #3498db; color: white; border: none; border-radius: 4px; padding: 8px 12px; cursor: pointer; font-size: 0.9rem; transition: all 0.2s; }
        .btn:hover { background: #2980b9; }
        .filter-control input[type="range"] { width: 120px; }
        .filter-control input[type="text"] { width: 250px; padding: 0.35rem; border: 1px solid #ddd; border-radius: 4px; font-size: 0.9rem; }
        .filter-control input:disabled { opacity: 0.5; }
        .filter-control .btn-icon { padding: 0.35rem 0.6rem; margin: 0; font-size: 1rem; line-height: 1; }
        #threshold-value, #hop-value { min-width: 1.5rem; text-align: center; font-weight: 600; color: #2c3e50; font-size: 0.9rem; }
        .graph-legend { display: flex; gap: 1.5rem; margin-top: 0.5rem; padding: 0.5rem; font-size: 0.9rem; color: #666; }
        .legend-item { display: flex; align-items: center; gap: 0.5rem; }
        .spacing-controls { display: flex; gap: 2rem; margin-top: 1rem; padding: 0.75rem; background: #f8f9fa; border-radius: 8px; justify-content: center; }
        .spacing-control { display: flex; align-items: center; gap: 0.5rem; }
        .spacing-control label { color: #666; font-size: 0.9rem; font-weight: 500; }
        .spacing-control input[type="range"] { width: 150px; }
        .spacing-control span { min-width: 2rem; text-align: center; font-weight: 600; color: #2c3e50; }
        .legend-color { width: 16px; height: 16px; border-radius: 3px; }
        .legend-color.high-coupling { background: #ff6b6b; }
        .legend-color.cycle-edge { background: #9b59b6; }
        th[data-sort] { cursor: pointer; user-select: none; }
        th[data-sort]:hover { background: #e9ecef; }
        th[title] { cursor: help; }
        .sort-indicator { font-size: 0.8em; color: #666; margin-left: 0.25rem; }
        th[aria-sort="ascending"] .sort-indicator,
        th[aria-sort="descending"] .sort-indicator { color: #3498db; font-weight: bold; }
        .pagination-controls { display: flex; justify-content: space-between; align-items: center; margin-top: 1rem; padding-top: 1rem; border-top: 1px solid #ecf0f1; }
        .page-size-selector { display: flex; align-items: center; gap: 0.5rem; }
        .page-size-selector label { color: #666; font-size: 0.9rem; font-weight: 500; }
        .page-size-selector select { padding: 0.4rem 0.6rem; border: 1px solid #ddd; border-radius: 4px; font-size: 0.9rem; cursor: pointer; background: white; }
        .page-navigation { display: flex; align-items: center; gap: 0.5rem; }
        .btn-page { background: #f8f9fa; border: 1px solid #dee2e6; border-radius: 4px; padding: 0.4rem 0.75rem; cursor: pointer; font-size: 1rem; line-height: 1; transition: all 0.2s; }
        .btn-page:hover:not(:disabled) { background: #e9ecef; border-color: #adb5bd; }
        .btn-page:disabled { opacity: 0.4; cursor: not-allowed; }
        .page-info { color: #666; font-size: 0.9rem; min-width: 100px; text-align: center; }
        footer { text-align: center; color: #666; margin-top: 30px; padding: 20px; font-size: 0.85rem; }

        /* DSM Modal Styles */
        .dsm-modal { display: none; position: fixed; top: 0; left: 0; width: 100%; height: 100%; background: rgba(0,0,0,0.8); z-index: 10000; }
        .dsm-modal.active { display: flex; align-items: center; justify-content: center; }
        .dsm-modal-content { background: white; width: 95%; height: 95%; border-radius: 8px; display: flex; flex-direction: column; overflow: hidden; }
        .dsm-modal-header { padding: 1.5rem; border-bottom: 2px solid #ecf0f1; display: flex; justify-content: space-between; align-items: center; flex-shrink: 0; }
        .dsm-modal-header h2 { margin: 0; color: #2c3e50; display: flex; align-items: center; gap: 0.75rem; }
        #dsm-back-btn { margin-right: 0.5rem; }
        .dsm-modal-controls { display: flex; align-items: center; gap: 1rem; }
        .dsm-modal-controls label { color: #666; font-size: 0.9rem; font-weight: 500; }
        .dsm-modal-controls select { padding: 0.5rem; border: 1px solid #ddd; border-radius: 4px; font-size: 0.9rem; cursor: pointer; background: white; }
        .dsm-zoom-controls { display: flex; align-items: center; gap: 0.25rem; }
        .dsm-table-wrapper { flex: 1; overflow: auto; padding: 0.5rem; position: relative; min-height: 0; display: flex; justify-content: center; align-items: center; }
        .dsm-table { border-collapse: collapse; border-spacing: 0; font-size: 15px; user-select: none; margin: 0; width: max-content; transition: transform 0.2s ease; }
        .dsm-table th, .dsm-table td { border: 1px solid #ddd; padding: 0; margin: 0; }
        .dsm-table td { text-align: center; width: 20px; min-width: 20px; max-width: 20px; overflow: hidden; }
        .dsm-row-header { background: #f5f5f5; font-weight: 600; text-align: right !important; padding: 2px 8px 2px 4px; white-space: nowrap; font-size: 14px; border-right: 2px solid #aaa; width: auto; min-width: fit-content; position: sticky; left: 0; z-index: 2; }
        .dsm-col-header { background: #f5f5f5; font-weight: 600; padding: 0; border-bottom: 2px solid #aaa; height: 100px; vertical-align: bottom; width: 20px; min-width: 20px; max-width: 20px; text-align: center; position: sticky; top: 0; z-index: 2; }
        .dsm-table th.dsm-row-header.dsm-col-header { height: 20px; width: auto; max-width: 150px; background: transparent !important; border: none !important; z-index: 3; pointer-events: none; }
        .dsm-table th.dsm-row-header.dsm-col-header.dsm-highlight-row,
        .dsm-table th.dsm-row-header.dsm-col-header.dsm-highlight-col { background: transparent !important; transform: none !important; }
        .vertical-text { writing-mode: vertical-rl; transform: rotate(180deg); white-space: nowrap; padding: 2px 1px; font-size: 14px; display: inline-block; max-width: 20px; }
        .dsm-cell { width: 20px; height: 20px; min-width: 20px; max-width: 20px; min-height: 20px; max-height: 20px; padding: 1px; cursor: pointer; transition: all 0.15s; font-weight: 500; font-size: 13px; line-height: 18px; box-sizing: border-box; }
        .dsm-self { background: #e3f2fd; font-weight: bold; color: #1976d2; }
        .dsm-forward { background: #c8e6c9; color: #2e7d32; }
        .dsm-backward { background: #ffcdd2; color: #c62828; font-weight: bold; }
        .dsm-cycle { background: #e1bee7; color: #6a1b9a; font-weight: bold; }
        .dsm-none { background: transparent; color: transparent; cursor: default; border: none; border-right: 1px solid #ddd; border-bottom: 1px solid #ddd; }
        .dsm-none.dsm-in-grid { background: #fafafa; border: 1px solid #ddd !important; }
        .dsm-cell:hover:not(.dsm-none) { background: #fff59d !important; transform: scale(1.1); z-index: 5; box-shadow: 0 0 4px rgba(0,0,0,0.3); }
        .dsm-cell.dsm-highlight-row { background: #fff9c4 !important; transform: scaleY(1.15); z-index: 4; }
        .dsm-cell.dsm-highlight-col { background: #fff9c4 !important; transform: scaleX(1.15); z-index: 4; }
        th.dsm-row-header.dsm-highlight-row { background: #fff9c4 !important; transform: scaleY(1.15); z-index: 4; }
        th.dsm-col-header.dsm-highlight-col { background: #fff9c4 !important; transform: scaleX(1.15); z-index: 4; }
        /* Package grouping visual indicators - must come after other cell styles to override */
        .dsm-cell.dsm-group-boundary-row { border-top: 3px solid #2c3e50 !important; }
        .dsm-cell.dsm-group-boundary-col { border-left: 3px solid #2c3e50 !important; }
        .dsm-package-label { background: #f5f5f5 !important; color: #2c3e50 !important; font-weight: bold; font-size: 11px; padding: 2px 4px !important; text-align: center !important; border: none !important; white-space: nowrap; min-width: fit-content; font-style: italic; cursor: default; position: sticky; left: 0; z-index: 2; }
        .dsm-package-label-col { writing-mode: vertical-rl; transform: rotate(180deg); padding: 2px 1px !important; height: 60px; position: sticky; top: 0; z-index: 2; background: #f5f5f5 !important; }
        .dsm-legend { padding: 0.75rem 1rem; background: white; border-top: 1px solid #dee2e6; display: flex; align-items: center; gap: 1.5rem; flex-wrap: wrap; flex-shrink: 0; }
        .dsm-legend-title { font-weight: 600; color: #2c3e50; font-size: 0.9rem; }
        .dsm-legend-item { display: flex; align-items: center; gap: 0.5rem; font-size: 0.85rem; color: #495057; }
        .dsm-legend-box { width: 16px; height: 16px; border: 1px solid #aaa; flex-shrink: 0; }
        .dsm-legend-self { background: #e3f2fd; }
        .dsm-legend-forward { background: #c8e6c9; }
        .dsm-legend-backward { background: #ffcdd2; }
        .dsm-legend-cycle { background: #e1bee7; }
        .dsm-legend-none { background: #fafafa; }
        .dsm-analysis-panel { padding: 1rem; background: #f8f9fa; border-top: 1px solid #dee2e6; flex-shrink: 0; display: grid; grid-template-columns: repeat(auto-fit, minmax(300px, 1fr)); gap: 1.5rem; }
        .dsm-analysis-section { display: flex; flex-direction: column; }
        .dsm-analysis-panel h3 { color: #2c3e50; margin-bottom: 0.75rem; font-size: 1rem; border-bottom: 2px solid #dee2e6; padding-bottom: 0.5rem; }
        .dsm-analysis-panel h4 { color: #495057; margin-top: 0.75rem; margin-bottom: 0.5rem; font-size: 0.9rem; font-weight: 600; }
        .dsm-analysis-panel p { margin-bottom: 0.5rem; font-size: 0.85rem; line-height: 1.4; }
        .dsm-analysis-metric { display: flex; justify-content: space-between; align-items: center; padding: 0.25rem 0; }
        .dsm-analysis-metric-label { color: #495057; font-size: 0.85rem; }
        .dsm-analysis-metric-value { font-weight: 600; font-size: 0.9rem; }
        .dsm-analysis-panel ul { margin: 0.5rem 0 0 1rem; font-size: 0.85rem; list-style-type: disc; }
        .dsm-analysis-panel li { margin-bottom: 0.25rem; line-height: 1.4; }
        .tangle-item { color: #c62828; font-weight: 500; }
        .tangle-detail { color: #666; font-weight: normal; font-size: 0.85em; }
        .btn { background: #3498db; color: white; border: none; border-radius: 4px; padding: 0.5rem 1rem; cursor: pointer; font-size: 0.9rem; transition: all 0.2s; }
        .btn:hover { background: #2980b9; }
        /* Strength-based color gradient */
        .dsm-strength-0 { background: #f8f9fa; }
        .dsm-strength-1 { background: #e3f2fd; }
        .dsm-strength-2 { background: #bbdefb; }
        .dsm-strength-3 { background: #90caf9; }
        .dsm-strength-4 { background: #64b5f6; }
        .dsm-strength-5 { background: #42a5f5; }
        .dsm-strength-6 { background: #2196f3; }
        .dsm-strength-7 { background: #1e88e5; }
        .dsm-strength-8 { background: #1976d2; }
        .dsm-strength-9 { background: #1565c0; }
        /* Instability-based coloring */
        .dsm-inst-stable { background: #c8e6c9; color: #2e7d32; }
        .dsm-inst-balanced { background: #fff9c4; color: #f57f17; }
        .dsm-inst-unstable { background: #ffcdd2; color: #c62828; }
        /* Export dropdown */
        .export-dropdown { position: relative; display: inline-block; }
        .export-menu { display: none; position: absolute; right: 0; top: 100%; margin-top: 0.25rem; background: white; border: 1px solid #dee2e6; border-radius: 4px; box-shadow: 0 2px 8px rgba(0,0,0,0.15); min-width: 150px; z-index: 1000; }
        .export-menu.active { display: block; }
        .export-menu a { display: block; padding: 0.5rem 1rem; color: #333; text-decoration: none; font-size: 0.9rem; cursor: pointer; }
        .export-menu a:hover { background: #f5f5f5; }

        /* Visualization Modal Styles */
        .viz-modal { display: none; position: fixed; top: 0; left: 0; width: 100%; height: 100%; background: rgba(0,0,0,0.7); backdrop-filter: blur(3px); z-index: 9999; }
        .viz-modal.active { display: flex; align-items: center; justify-content: center; }
        .viz-modal-content { background: white; border-radius: 12px; width: 95%; height: 90%; display: flex; flex-direction: column; box-shadow: 0 20px 60px rgba(0,0,0,0.3); overflow: hidden; }
        .viz-modal-header { display: flex; justify-content: space-between; align-items: center; padding: 20px 30px; border-bottom: 2px solid #e0e0e0; flex-shrink: 0; }
        .viz-modal-header h2 { margin: 0; color: #2c3e50; }
        .viz-wizard-panel { width: 280px; padding: 20px; border-right: 1px solid #e0e0e0; overflow-y: auto; background: #f8f9fa; flex-shrink: 0; }
        .wizard-section { margin-bottom: 20px; }
        .wizard-section label { display: block; font-weight: 600; margin-bottom: 8px; color: #2c3e50; }
        .wizard-section select { width: 100%; padding: 8px; border: 1px solid #ddd; border-radius: 4px; background: white; font-size: 0.9rem; cursor: pointer; }
        .wizard-section input[type="checkbox"] { margin-right: 8px; }
        .btn-primary { width: 100%; background: #3498db; color: white; border: none; padding: 12px; border-radius: 6px; font-weight: 600; cursor: pointer; transition: background 0.2s; font-size: 0.9rem; }
        .btn-primary:hover { background: #2980b9; }
        .btn-export { padding: 6px 12px; margin-right: 5px; background: #95a5a6; color: white; border: none; border-radius: 4px; cursor: pointer; font-size: 0.85rem; transition: background 0.2s; }
        .btn-export:hover { background: #7f8c8d; }
        .viz-canvas-wrapper { flex: 1; position: relative; overflow: hidden; background: #f5f5f5; display: flex; align-items: center; justify-content: center; }
        .viz-canvas-wrapper canvas { display: block; cursor: crosshair; }
        .viz-tooltip { position: absolute; background: rgba(0, 0, 0, 0.9); color: white; padding: 12px 16px; border-radius: 6px; pointer-events: none; opacity: 0; transition: opacity 0.2s; z-index: 10000; max-width: 300px; font-size: 0.9em; line-height: 1.4; }
        .viz-tooltip.active { opacity: 1; }

        /* Skeleton Loading States */
        .skeleton {
            background: linear-gradient(90deg,
                #f0f0f0 25%,
                #e0e0e0 50%,
                #f0f0f0 75%
            );
            background-size: 200% 100%;
            animation: shimmer 1.5s ease-in-out infinite;
            border-radius: 4px;
        }

        @keyframes shimmer {
            0% { background-position: 200% 0; }
            100% { background-position: -200% 0; }
        }

        /* Respect reduced motion preference */
        @media (prefers-reduced-motion: reduce) {
            .skeleton {
                animation: none;
                background: #e0e0e0;
            }
        }

        /* Skeleton size variants matching report sections */
        .skeleton-graph {
            width: 100%;
            height: 600px;
            margin-bottom: 20px;
        }

        .skeleton-table {
            width: 100%;
            min-height: 400px;
            margin-bottom: 20px;
        }

        .skeleton-summary {
            width: 100%;
            height: 150px;
            margin-bottom: 20px;
        }

        .skeleton-dsm {
            width: 100%;
            height: 500px;
            margin-bottom: 20px;
        }

        .skeleton-header {
            width: 60%;
            height: 32px;
            margin-bottom: 16px;
        }

        .skeleton-text {
            width: 100%;
            height: 20px;
            margin-bottom: 8px;
        }

        .skeleton-text.short {
            width: 40%;
        }

        /* Loading state visibility helpers */
        .loading-state {
            display: block;
        }

        .loaded-state {
            display: none;
        }

        .data-loaded .loading-state {
            display: none;
        }

        .data-loaded .loaded-state {
            display: block;
        }

        /* Section-level error styling */
        .section-error {
            background-color: #fff3cd;
            border: 1px solid #ffc107;
            border-radius: 4px;
            padding: 15px;
            margin: 10px 0;
        }

        .section-error h4 {
            margin-top: 0;
            color: #856404;
        }

        .section-error code {
            background: #f8f9fa;
            padding: 2px 6px;
            border-radius: 3px;
            font-family: monospace;
        }
    """.trimIndent()
}
