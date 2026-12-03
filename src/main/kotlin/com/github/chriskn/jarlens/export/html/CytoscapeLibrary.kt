package com.github.chriskn.jarlens.export.html

/**
 * Cytoscape.js library loader
 * Using CDN for initial implementation - can be embedded later if needed
 */
object CytoscapeLibrary {
    /**
     * Returns script tags to load Cytoscape.js and its extensions from CDN
     */
    val cdnScripts: String = """
        <!-- Cytoscape.js core library -->
        <script src="https://cdnjs.cloudflare.com/ajax/libs/cytoscape/3.28.1/cytoscape.min.js"></script>

        <!-- Cytoscape.js layout extensions -->
        <script src="https://unpkg.com/layout-base/layout-base.js"></script>
        <script src="https://unpkg.com/cose-base/cose-base.js"></script>
        <script src="https://unpkg.com/cytoscape-fcose/cytoscape-fcose.js"></script>

        <!-- Dagre layout (hierarchical) -->
        <script src="https://unpkg.com/dagre@0.8.5/dist/dagre.min.js"></script>
        <script src="https://unpkg.com/cytoscape-dagre@2.5.0/cytoscape-dagre.js"></script>

        <!-- Expand/collapse extension for compound nodes -->
        <script src="https://unpkg.com/cytoscape-expand-collapse@4.1.0/cytoscape-expand-collapse.js"></script>
    """.trimIndent()
}
