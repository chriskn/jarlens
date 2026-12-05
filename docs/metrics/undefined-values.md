---
title: "Undefined metric values"
description: "When a metric such as instability or TCC is undefined, and how CSV, Excel, JSON and HTML show it."
---

# Undefined values

Some metrics are undefined for some classes or packages. They are an empty field in CSV, an empty cell in Excel, `null` in JSON and a dash (–) in HTML. Every format writes a number the same way: counts as whole numbers, ratios and averages rounded to three decimals (in Excel real numbers with the formats `0` and `0.000`, so a column sorts by its values):

- **Instability** when Ca = Ce = 0 (nothing depends on it and it depends on nothing inside the JAR)
- **TCC** when the class has no instance fields or fewer than 2 methods
- **Accessor Ratio** and **Delegation Ratio** when the class has no behavioural methods (interfaces with only abstract methods, classes with only constructors, enums with only `values` and `valueOf`)
- **Distance from the main sequence** when instability is undefined
- **Data Class Share** for a package without classes

`Enclosing Method` and `First Line` are empty when unknown (`null` in JSON): `First Line` without debug info, for methods without a body, and for code the Kotlin compiler generates without line numbers.

LCOM4 is 1 for classes without instance fields (no state to split).
