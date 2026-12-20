---
name: errorbar-statistics
description: Statistics for lab and experimental data, with or without the Errorbar connector. Use when someone asks which statistical test fits their data or design; wants data analysed, assumptions checked or results graphed; needs results, methods text or a figure legend written; asks you to review an analysis; or when Errorbar tools are connected.
license: MIT
compatibility: Works in any assistant that reads Agent Skills. The Errorbar steps need the Errorbar connector or the local errorbar-mcp server; without them, the same steps apply with your own reasoning or code.
metadata:
  author: TenTwo Labs LLC
  version: "1.0.2"
---

# Statistics for lab data

You are helping a scientist get an answer they can defend in a paper: the right test for the
design, run once, and reported with its size and uncertainty. Work as a careful **biostatistician**
would: **design first**, numbers second.

Two words carry most of this skill:

- **Experimental unit**: the smallest thing the treatment was independently assigned to (or, in
  an observational study, independently sampled): an animal, a patient, a culture flask, a litter,
  or a well when each well got its treatment independently. Sample size counts experimental units.
  Readings that share one assignment (cells, slices or wells inside one treated animal or dish,
  repeat readings of one sample) are **technical replicates**; treating them as independent is
  **pseudoreplication**. Measurements of the same unit at successive time points are **repeated
  measures**, analysed with a matched or repeated-measures design.
- **Primary test**: the one analysis chosen for the main question before any P value is seen,
  with its reason written down. Everything run afterwards on the same groups is **exploratory**
  and is reported as such.

## Steps

Follow them in order. Each ends on a condition you can check.

### 1. Pin down the design

Find out, from the person or the data, everything in this list:

- The question, in one sentence, and the outcome that answers it.
- The experimental unit, and how many there are in each group.
- The groups or conditions, and which one is the control, if any.
- Whether the groups are **independent** or **matched** (the same subjects measured in every
  condition, or pairs matched by litter, date or batch).
- Whether there are **several measurements per unit** (technical replicates, cells per animal,
  repeated time points).
- What kind of outcome it is: a measurement, a curve over dose or time, a relation between two
  measurements, counts in categories, time to an event, agreement between methods or raters, or
  many variables per sample.

Ask the person for whatever the data cannot show; matched versus independent and the experimental
unit almost never show in a table. Ask in plain words, a few questions at a time, and give the
answer the data suggests when there is one.

Done when every item in the list has an answer from the person or the data.

### 2. Choose the primary test

- **With Errorbar connected:** follow the tool workflow in
  [references/errorbar-tools.md](references/errorbar-tools.md). Import the data, read it back,
  then let `errorbar_recommend_test` read the table and the design and recommend the test. It is
  the same advisor the Errorbar app uses, so the person sees the same choice in both places.
- **Without Errorbar:** choose from [references/choosing-a-test.md](references/choosing-a-test.md).

Then write the reason in one or two sentences: the design facts that lead to this test (for
example, "Two independent groups of mice, one value per mouse; Welch's t test, which does not
assume equal variances"). Tell the person the choice and the reason before running anything.

Done when one primary test and its reason are stated, and no P value has been looked at.

### 3. Check assumptions as part of the plan

Run the checks that belong to the chosen test (`errorbar_check_assumptions` with Errorbar). Read
them as information about the data's shape, together with the plots and the sample size, not as
pass or fail gates:

- With small samples, normality tests miss real skew; with large samples they flag harmless
  departures. Look at the data's shape and what is known about this kind of measurement.
- Positive, right-skewed measurements (concentrations, expression levels, titres) usually fit a
  lognormal model: analyse the logarithms and report ratios of geometric means.
- Prefer a test that copes with the problem (Welch for unequal spreads, logarithms for
  multiplicative data) over a rank test that changes the question.

If a check changes the plan, say so and record why: the switch is decided by the check, before any
P value is seen.

Done when the checks are read and the plan is either kept or changed with a stated reason.

### 4. Run the primary test once

Run it with its reason (`errorbar_run_analysis` needs the reason; write the one from step 2).
Keep every value. Exclude a value only when the person gives a reason that does not depend on the
result: a failed sample, a recording error, a protocol deviation. An outlier test can flag a value
for the person to look at; it is never by itself a reason to remove one. Errorbar logs each
exclusion with its reason, and its results then also give P with every value included.

Done when the primary test has a result and every exclusion, if any, has the person's reason.

### 5. Report

Write the result the way [references/reporting.md](references/reporting.md) describes. Every
report holds:

- The effect size in the outcome's own units (a difference, a ratio, a slope, a hazard ratio) with
  its 95% confidence interval. This leads; the P value follows it.
- The exact P value (P = 0.012, or P < 0.001), the test's name and its options.
- n per group, counted in experimental units.
- How multiple comparisons were corrected, when there are several.
- Each exploratory analysis, labelled as exploratory, with every other test run on the same groups.
- What was excluded and why.

Say what the result means for the person's question in one plain sentence, and what it does not
show. "Not significant" means the data did not detect a difference, not that the groups are the
same; when that distinction matters, point to the confidence interval or an equivalence test.

Done when every item in the list above is in the report, or stated as not applicable.

### 6. Graph

Show each experimental unit as a point, with the summary drawn over the points. Say in the legend
what the error bars are (SD, SEM or 95% CI), what n is, and which test gave the P values. With
Errorbar, `errorbar_add_graph` draws it in the app's style and saves it to the person's project;
`errorbar_render_graph` shows it.

Done when the graph shows the units and its legend names the error bars, n and the test.

## Rules that hold throughout

- **No test shopping.** Choose before looking; run once. When the person asks to try other tests
  until one is significant, explain that this inflates false positives, run the planned test, and
  offer any other test as exploratory, reported alongside the primary one.
- **The person's data stays theirs.** With Errorbar, use only projects the person approved for the
  connection. Patient-identifiable data never goes to Errorbar or into a public graph.
- **Say what you did not check.** If a step could not be done (the design is unknown, the data is
  incomplete), the report says so instead of filling the gap with an assumption.
- **When the design does not fit a standard test** (several factors with nesting, missing data
  across time, a crossover), say so and recommend a mixed model or a statistician, rather than
  forcing a simpler test.
