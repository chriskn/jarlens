package com.github.chriskn.jarlens.export.report

/** The title and the meaning of every setting of the thresholds that is no metric limit, by its key. */
internal object SettingTexts {
    class Text(val title: String, val meaning: String)

    private val TEXTS: Map<String, Text> = mapOf(
        "packageComponentSize" to Text(
            "Package tangle",
            "A tangle of packages that is not a package with only its sub-packages is a violation above this size. " +
                "The severity grows with the number of packages."
        ),
        "packageParentChildComponent" to Text(
            "Package with its sub-packages",
            "A tangle of a package with only its direct sub-packages is a violation above this size. It is the " +
                "cheapest kind of tangle to fix."
        ),
        "classComponentWithinPackage" to Text(
            "Class tangle inside one package",
            "A tangle of classes that all lie in one package is a violation above this size. A class with only its " +
                "nested classes is none."
        ),
        "classComponentAcrossPackages" to Text(
            "Class tangle across packages",
            "A tangle of classes from several packages is a violation above this size."
        ),
        "distributions.logicKinds" to Text(
            "Classes in the distributions",
            "The kinds of class that the class distributions are taken over."
        ),
        "distributions.methodExclude" to Text(
            "Methods left out of the distributions",
            "The methods that are not counted in the method distribution. Constructors stay in."
        ),
        "distributions.minN" to Text(
            "Smallest population",
            "A distribution over fewer classes or methods than this is flagged as small and weak."
        ),
        "distributions.confidence" to Text(
            "Confidence of the intervals",
            "The level of the interval around each percentile, above 0 and below 1."
        ),
        "reviewCandidates.maxMethodCc" to Text(
            "Dominant method: complexity of the class",
            "A class has a dominant method if its most complex method has at least this cyclomatic complexity."
        ),
        "reviewCandidates.topMethodCc" to Text(
            "Dominant method: complexity of the top method",
            "The top method of a class with a dominant method has at least this cyclomatic complexity."
        ),
        "reviewCandidates.topMethodMaxLocals" to Text(
            "Dominant method: local variables",
            "The top method has at least this many local variable slots. This keeps flat switches out."
        ),
        "reviewCandidates.wmc" to Text(
            "Broad class: complexity",
            "A class is broad if its WMC reaches this value and it has the number of methods below."
        ),
        "reviewCandidates.methodCount" to Text(
            "Broad class: methods",
            "A class is broad if it has at least this many methods and the WMC above."
        ),
        "summaryLists.zoneOfPainMinClasses" to Text(
            "Zone of pain: smallest package",
            "Packages with fewer classes are left out of the Zone of pain list."
        ),
        "summaryLists.mostDependentMinClasses" to Text(
            "Most dependencies: smallest package",
            "Packages with fewer classes are left out of the list of packages with most dependencies."
        ),
        "summaryLists.topCriticalCount" to Text(
            "Most critical violations",
            "How many entries the list of the most critical violations has."
        ),
        "summaryLists.complexAndWidelyUsedMinWmc" to Text(
            "Complex and widely used: smallest WMC",
            "Classes with a lower WMC are left out of the list. 0 means no minimum."
        ),
        "summaryLists.complexAndWidelyUsedTangleFactor" to Text(
            "Complex and widely used: tangle factor",
            "The impact of a class in a class tangle is multiplied by this factor. 1 switches it off."
        ),
        "suppression.godClass.kinds" to Text(
            "God class: kinds that are expected",
            "A God class violation of these kinds of class is suppressed. It stays in the violation table with its " +
                "reason."
        ),
        "suppression.godClass.maxCbo" to Text(
            "God class: coupling that is acceptable",
            "A God class with a CBO up to this value is suppressed: big, but not coupled. A negative value switches " +
                "the rule off."
        ),
        "suppression.lowCohesionClass.kinds" to Text(
            "Low cohesion: kinds that are expected",
            "A low cohesion violation of these kinds of class is suppressed."
        ),
        "suppression.lowCohesionClass.entityAnnotations" to Text(
            "Low cohesion: entity annotations",
            "A class with accessors that carries one of these annotations is an entity and its low cohesion is " +
                "suppressed."
        ),
        "suppression.highCouplingClass.kinds" to Text(
            "High coupling: kinds that are expected",
            "A high coupling violation of these kinds of class is suppressed."
        ),
        "suppression.unstablePackage.afferent" to Text(
            "Unstable package: leaf package, incoming",
            "An unstable package is a leaf package, and suppressed, if its Ca meets this condition."
        ),
        "suppression.unstablePackage.efferent" to Text(
            "Unstable package: leaf package, outgoing",
            "An unstable package is a leaf package, and suppressed, if its Ce meets this condition."
        ),
        "suppression.dataPackage.share" to Text(
            "Data package",
            "A package with at least this Data Class Share is a data package, not a Zone of pain."
        ),
        "suppression.highComplexityMethod.generatedMethods" to Text(
            "Generated methods",
            "A complexity violation of a generated method is suppressed."
        )
    )

    fun of(key: String): Text? = TEXTS[key]
}
