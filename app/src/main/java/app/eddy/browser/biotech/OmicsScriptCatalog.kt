package app.eddy.browser.biotech

enum class OmicsScriptCategory(val label: String) {
    ALL("All (47)"),
    CORE_01_14("Core Omics (01–14)"),
    QC_15_24("QC & Design (15–24)"),
    PLOTS_25_36("Plotting (25–36)"),
    MULTIOMICS_37_45("Multi-Omics (37–45)"),
}

data class OmicsScriptSpec(
    val number: Int,
    val fileName: String,
    val title: String,
    val category: OmicsScriptCategory,
    val summary: String,
    val cliUsage: String,
    val keyMethods: String,
    val linkedLabMode: OmicsLabMode,
    val pythonCode: String,
)

/**
 * Complete registry of the 45 Low-Hardware Omics & Multi-Omics Python pipelines plus shared helpers
 * (`ph_lite.py` and `mo_common.py`), linking each script to its on-device interactive lab runner.
 */
object OmicsScriptCatalog {

    val SCRIPTS: List<OmicsScriptSpec> = listOf(
        OmicsScriptSpec(
            number = 0,
            fileName = "ph_lite.py",
            title = "Shared Plot & Stats Helpers (ph_lite)",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "300-DPI PNG/PDF panel saver with external legend box, Benjamini-Hochberg FDR, Volcano, PCA & Welch/ANOVA row tests.",
            cliUsage = "from ph_lite import save_panel, bh, volcano_panel, pca_panel, two_or_more_groups_test",
            keyMethods = "BH FDR (multipletests fdr_bh), Welch t-test / one-way ANOVA, 2000-HVG PCA",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                def bh(p):
                    p = np.asarray(p, float); out = np.full_like(p, np.nan); ok = ~np.isnan(p)
                    out[ok] = multipletests(p[ok], method="fdr_bh")[1]; return out

                def two_or_more_groups_test(df, groups):
                    g = pd.Series(groups, index=df.columns).astype(str); lv = sorted(g.unique())
                    arr = [df.loc[:, g == k].values for k in lv]
                    if len(lv) == 2:
                        t, p = stats.ttest_ind(arr[1], arr[0], axis=1, equal_var=False, nan_policy="omit")
                        res = pd.DataFrame({"effect": arr[1].mean(1) - arr[0].mean(1), "stat": t, "p": p}, index=df.index)
                    else:
                        F, p = stats.f_oneway(*arr, axis=1)
                        res = pd.DataFrame({"effect": np.nanmax([a.mean(1) for a in arr], 0) - np.nanmin([a.mean(1) for a in arr], 0), "stat": F, "p": p}, index=df.index)
                    res["padj"] = bh(res["p"].values); return res.sort_values("padj")
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 0,
            fileName = "mo_common.py",
            title = "Multi-Omics Block-Scaling Helper (mo_common)",
            category = OmicsScriptCategory.MULTIOMICS_37_45,
            summary = "Loads matched multi-omics layers (features × samples), filters missingness, selects top-variable features, and unit-block-scales.",
            cliUsage = "from mo_common import load_layers, zblock",
            keyMethods = "Matched sample intersection, row median imputation, z.T / sqrt(n_features) block scaling",
            linkedLabMode = OmicsLabMode.MOFA_SNF_MULTIOMICS,
            pythonCode = """
                def load_layers(files, meta_file, topvar=2000, min_cols=3):
                    meta = pd.read_csv(meta_file, index_col=0)
                    L = {os.path.splitext(os.path.basename(f))[0]: pd.read_csv(f, index_col=0) for f in files}
                    common = [s for s in meta.index if all(s in d.columns for d in L.values())]
                    out = {}
                    for k, d in L.items():
                        d = d[common].dropna(thresh=int(.8 * len(common)))
                        d = d.apply(lambda r: r.fillna(r.median()), axis=1)
                        d = d.loc[d.var(axis=1).nlargest(min(topvar, len(d))).index]; out[k] = d
                    return out, meta.loc[common]

                def zblock(d):
                    z = d.sub(d.mean(1), axis=0).div(d.std(1).replace(0, 1), axis=0)
                    return z.T / np.sqrt(z.shape[0])
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 1,
            fileName = "01_quantify.py",
            title = "01 · Raw FASTQ → Salmon Quantification",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "Low-RAM transcript quantification from paired or single-end FASTQ reads via Salmon selective alignment.",
            cliUsage = "python 01_quantify.py index_dir samples.tsv out_dir",
            keyMethods = "salmon quant -l A --validateMappings → quant.sf / tximport",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                for r in csv.DictReader(open(sheet), delimiter="\t"):
                    cmd = ["salmon", "quant", "-i", index, "-l", "A", "-p", "4", "--validateMappings",
                           "-o", os.path.join(out, r["sample"])]
                    cmd += (["-1", r["fq1"], "-2", r["fq2"]] if r.get("fq2") else ["-r", r["fq1"]])
                    subprocess.run(cmd, check=True)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 2,
            fileName = "02_bulk_de.py",
            title = "02 · Bulk RNA-seq DE, ANOVA & Clustered Heatmap",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "End-to-end count matrix QC, log2CPM, PyDESeq2 Wald contrasts, multi-group ANOVA, Volcano/MA/PCA/Heatmap, and Enrichr export.",
            cliUsage = "python 02_bulk_de.py counts.csv metadata.csv out_dir [ref_level]",
            keyMethods = "Low-count filter (>=10 in >=20%), PyDESeq2 Wald BH, one-way ANOVA, 2000-HVG PCA",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                counts = counts[(counts >= 10).sum(axis=1) >= max(2, int(0.2 * counts.shape[1]))]
                cpm = counts / counts.sum() * 1e6; logcpm = np.log2(cpm + 1)
                dds = DeseqDataSet(counts=counts.T, metadata=meta, design="~condition", quiet=True); dds.deseq2()
                for c in case:
                    st = DeseqStats(dds, contrast=["condition", c, ref], quiet=True); st.summary()
                    results[c] = st.results_df.dropna(subset=["padj"]).sort_values("padj")
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 3,
            fileName = "03_sc_lowmem.py",
            title = "03 · Single-Cell Low-RAM Backed h5ad + Pseudobulk",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "Disk-backed AnnData subsampling into RAM, MT% QC, 2000 HVG, sparse-safe scaling, ARPACK PCA, Leiden, UMAP, and sample-level pseudobulk.",
            cliUsage = "python 03_sc_lowmem.py data.h5ad out_dir [n_cells=30000] [sample_key] [condition_key]",
            keyMethods = "sc.read_h5ad(backed='r'), CSR sparse matrix, Leiden igraph, sample pseudobulk sum",
            linkedLabMode = OmicsLabMode.DECONVOLUTION_PEAKS,
            pythonCode = """
                ad = sc.read_h5ad(path, backed="r")
                idx = np.sort(rng.choice(ad.n_obs, size=min(n_cells, ad.n_obs), replace=False))
                ad = ad[idx].to_memory()
                sc.pp.normalize_total(ad, target_sum=1e4); sc.pp.log1p(ad)
                sc.pp.highly_variable_genes(ad, n_top_genes=2000)
                sc.tl.pca(ad, n_comps=30, svd_solver="arpack", mask_var="highly_variable")
                sc.pp.neighbors(ad, n_neighbors=15, n_pcs=30); sc.tl.leiden(ad, resolution=0.6); sc.tl.umap(ad)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 4,
            fileName = "04_venn_chord.py",
            title = "04 · Area-Proportional Venn & Pastel Chord Diagram",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "Computes 2/3-way DEG set intersection, union, and Jaccard similarity or renders quadratic-Bezier chord ribbons.",
            cliUsage = "python 04_venn_chord.py venn|chord out A.txt B.txt | links.csv",
            keyMethods = "Jaccard index |A∩B|/|A∪B|, quadratic Bezier PathPatch chord ribbons",
            linkedLabMode = OmicsLabMode.STOUFFER_META_FOREST,
            pythonCode = """
                inter = set.intersection(*sets); uni = set.union(*sets)
                jaccard = len(inter) / max(1, len(uni))
                pd.DataFrame({"gene": sorted(inter)}).to_csv(os.path.join(out, "venn_intersection.csv"), index=False)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 5,
            fileName = "05_roc_pr.py",
            title = "05 · Leakage-Safe Nested CV, ROC/PR & Bootstrap CI",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "5×3 Repeated Stratified K-Fold CV with SelectKBest inside each fold, L2 Logistic & Random Forest out-of-fold ROC/PR and 1000-bootstrap 95% CI.",
            cliUsage = "python 05_roc_pr.py features.csv out label_col [k_features=50]",
            keyMethods = "In-fold SelectKBest(f_classif), OOF ROC-AUC & Average Precision, 1000x bootstrap CI",
            linkedLabMode = OmicsLabMode.MOFA_SNF_MULTIOMICS,
            pythonCode = """
                pipe = make_pipeline(StandardScaler(), SelectKBest(f_classif, k=min(k, X.shape[1])), model)
                for tr, te in cv.split(X, y):
                    pipe.fit(X[tr], y[tr]); s[te] += pipe.predict_proba(X[te])[:, 1]; n[te] += 1
                s /= n; auc = roc_auc_score(y, s); ap = average_precision_score(y, s)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 6,
            fileName = "06_gsea_local.py",
            title = "06 · Offline Preranked GSEA with Local GMT",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "Runs 1000-permutation preranked GSEA against a local MSigDB/KEGG GMT file and plots top ±10 Normalized Enrichment Scores (NES).",
            cliUsage = "python 06_gsea_local.py ranked.csv sets.gmt out",
            keyMethods = "gseapy.prerank(permutation_num=1000, min_size=10, max_size=500), NES & FDR q-value",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                r = pd.read_csv(rk).dropna().drop_duplicates("gene").set_index("gene")["score"].sort_values(ascending=False)
                pre = gp.prerank(rnk=r, gene_sets=gmt, min_size=10, max_size=500, permutation_num=1000, seed=0)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 7,
            fileName = "07_proteo_metabo.py",
            title = "07 · Proteomics/Metabolomics MNAR Downshift & PLS-DA",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "Filters ≤50% missingness, log2 transforms, imputes MNAR via Perseus downshift N(μ−1.8σ, 0.3σ), runs Welch/ANOVA & 200-permutation PLS-DA.",
            cliUsage = "python 07_proteo_metabo.py table.csv meta.csv out [--no-log]",
            keyMethods = "Perseus MNAR downshift (μ - 1.8σ), PLSRegression CV accuracy + 200 permutations",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                for c in d.columns:
                    x = d[c]; mu, sd = x.mean(), x.std(); na = x.isna()
                    d.loc[na, c] = rng.normal(mu - 1.8 * sd, 0.3 * sd, na.sum())
                res = two_or_more_groups_test(d, g)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 8,
            fileName = "08_coexpression.py",
            title = "08 · WGCNA-lite Soft Threshold, TOM & Module-Trait r",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "Selects scale-free power β (R²≥0.8) on top 4000 variable genes, computes Topological Overlap Matrix (TOM), eigengenes, and trait correlations.",
            cliUsage = "python 08_coexpression.py logexpr.csv traits.csv out",
            keyMethods = "Scale-free topology fit, TOM = (A@A + A)/(min(k_i,k_j) + 1 - A), Module Eigengene PC1",
            linkedLabMode = OmicsLabMode.MOFA_SNF_MULTIOMICS,
            pythonCode = """
                A = C ** best; k = A.sum(1)
                TOM = (A @ A + A) / (np.minimum.outer(k, k) + 1 - A); np.fill_diagonal(TOM, 1)
                ME = {f"M{m}": PCA(1).fit_transform(X.loc[mod[mod == m].index].T).ravel() for m in modules}
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 9,
            fileName = "09_methylation.py",
            title = "09 · Methylation Beta → M-Values & DMP Volcano",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "Converts CpG Beta∈(0,1) to logit M-values log2(B/(1−B)) for valid parametric testing while reporting Δβ effect sizes.",
            cliUsage = "python 09_methylation.py beta.csv meta.csv out",
            keyMethods = "M = log2(Beta / (1 - Beta)), Welch/ANOVA on M, Volcano on Δβ (|Δβ| > 0.1)",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                B = pd.read_csv(b, index_col=0).clip(1e-3, 1 - 1e-3)
                M = np.log2(B / (1 - B)); res = two_or_more_groups_test(M, g)
                res["delta_beta"] = B.loc[res.index, g == lv[-1]].mean(1) - B.loc[res.index, g == lv[0]].mean(1)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 10,
            fileName = "10_microbiome.py",
            title = "10 · 16S/Shotgun Alpha Diversity, Bray-Curtis PCoA & PERMANOVA",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "Computes Shannon, Simpson & Observed richness (Kruskal-Wallis), Gower-centered Bray-Curtis PCoA, and 999-permutation PERMANOVA pseudo-F.",
            cliUsage = "python 10_microbiome.py counts.csv meta.csv out",
            keyMethods = "Shannon -Σp ln(p), Simpson 1-Σp², Bray-Curtis PCoA, 999-perm PERMANOVA pseudo-F",
            linkedLabMode = OmicsLabMode.MICROBIOME_PERMANOVA,
            pythonCode = """
                P = C / C.sum(); sh = -(P * np.log(P.where(P > 0, 1))).sum(); si = 1 - (P ** 2).sum()
                D = squareform(pdist(P.T.values, "braycurtis"))
                J = np.eye(n) - 1 / n; G = -0.5 * J @ (D ** 2) @ J; w, v = np.linalg.eigh(G)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 11,
            fileName = "11_variants.py",
            title = "11 · Pure-Python VCF Variant Summary & Ti/Tv Ratio",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "Streams gzipped or plain VCF calls without heavy dependencies, classifies SNV/INS/DEL/MNV, computes Ti/Tv ratio, and counts per chromosome.",
            cliUsage = "python 11_variants.py calls.vcf.gz out",
            keyMethods = "SNV Transition/Transversion ratio (2.0-2.1 WGS, 2.8-3.3 WES), per-chrom distribution",
            linkedLabMode = OmicsLabMode.VARIANTS_MANHATTAN_QQ,
            pythonCode = """
                t = "SNV" if len(ref) == 1 and len(alt) == 1 else ("INS" if len(alt) > len(ref) else "DEL")
                ti = snv.apply(lambda r: {r.ref, r.alt} in ({"A", "G"}, {"C", "T"}), axis=1)
                titv = ti.sum() / max(1, (~ti).sum())
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 12,
            fileName = "12_multiomics.py",
            title = "12 · Matched Multi-Omics Joint PCA & PLS Canonical Correlation",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "Block-scales matched omics layers by 1/√p for concatenated joint PCA and pairwise 2-component PLSCanonical correlation.",
            cliUsage = "python 12_multiomics.py out meta.csv layerA.csv layerB.csv [layerC.csv]",
            keyMethods = "Block scaling Z_k = zscore(X_k).T / sqrt(p_k), PLSCanonical component-1 Pearson r",
            linkedLabMode = OmicsLabMode.MOFA_SNF_MULTIOMICS,
            pythonCode = """
                Z[k] = d.T / np.sqrt(d.shape[0])
                pls = PLSCanonical(n_components=2).fit(Z[ks[i]].values, Z[ks[j]].values)
                a, b = pls.transform(Z[ks[i]].values, Z[ks[j]].values)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 13,
            fileName = "13_survival.py",
            title = "13 · Kaplan-Meier Survival, Log-Rank & Cox Proportional Hazards",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "Fits Kaplan-Meier survival curves with 95% CI, runs multivariate log-rank test, and fits multivariable Cox PH hazard ratios.",
            cliUsage = "python 13_survival.py clin.csv out time_col event_col group_col [covariates...]",
            keyMethods = "Kaplan-Meier product-limit estimator, log-rank test, CoxPH exp(coef) HR ± 95% CI",
            linkedLabMode = OmicsLabMode.SURVIVAL_KM,
            pythonCode = """
                lr = multivariate_logrank_test(d[tc], d[gc], d[ec])
                for k, s in d.groupby(gc):
                    KaplanMeierFitter().fit(s[tc], s[ec], label=f"{k} (n={len(s)})").plot_survival_function(ax=ax)
                cph = CoxPHFitter().fit(df_encoded, tc, ec)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 14,
            fileName = "14_build_report.py",
            title = "14 · Automated DOCX Figure Report & Panel ZIP Bundler",
            category = OmicsScriptCategory.CORE_01_14,
            summary = "Collects all generated 300-DPI PNG and PDF panels across output folders into a formatted Word report and publication ZIP archive.",
            cliUsage = "python 14_build_report.py report_dir out_folder1 [out_folder2 ...]",
            keyMethods = "python-docx figure assembly + ZIP_DEFLATED PNG/PDF archival",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                for p in sorted(glob.glob(os.path.join(d, "panels", "*.png"))):
                    doc.add_picture(p, width=Inches(5.2))
                    zf.write(p, f"{os.path.basename(d)}/{os.path.basename(p)}")
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 15,
            fileName = "15_geo_audit.py",
            title = "15 · Pre-Analysis NCBI GEO Series Metadata & Sample Auditor",
            category = OmicsScriptCategory.QC_15_24,
            summary = "Audits GSE accessions for GSM sample counts, platform IDs, characteristic channels, and supplementary count files prior to downloading.",
            cliUsage = "python 15_geo_audit.py out GSE1 GSE2 ...",
            keyMethods = "GEOparse brief soft parser, GSM characteristics_ch1 key-value extraction",
            linkedLabMode = OmicsLabMode.QC_POWER_DESIGN,
            pythonCode = """
                g = GEOparse.get_GEO(geo=a, destdir=out, silent=True, how="brief")
                S = pd.DataFrame([{"gsm": k, "title": v.metadata.get("title", [""])[0]} for k, v in g.gsms.items()])
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 16,
            fileName = "16_batch_correct.py",
            title = "16 · OLS Batch Effect Removal (limma removeBatchEffect) & PCA",
            category = OmicsScriptCategory.QC_15_24,
            summary = "Fits joint design matrix [1, Condition, Batch] via least squares and subtracts only the batch terms for visualization.",
            cliUsage = "python 16_batch_correct.py logexpr.csv meta.csv out",
            keyMethods = "OLS design D=[1, C, B], X_adj = X - B @ beta_batch, before/after batch PCA",
            linkedLabMode = OmicsLabMode.QC_POWER_DESIGN,
            pythonCode = """
                D = np.column_stack([np.ones(len(X.columns)), Cm.values, Bm.values])
                beta = np.linalg.lstsq(D, X.values.T, rcond=None)[0]
                adj = X.values.T - D[:, -nb:] @ beta[-nb:] if nb else X.values.T
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 17,
            fileName = "17_pathway_scores_anova.py",
            title = "17 · Sample-Level Pathway Z-Scores, ANOVA & Tukey HSD",
            category = OmicsScriptCategory.QC_15_24,
            summary = "Computes mean row-z pathway activity per sample from a GMT file, tests group differences via ANOVA + BH, and runs pairwise Tukey HSD.",
            cliUsage = "python 17_pathway_scores_anova.py logexpr.csv meta.csv sets.gmt out",
            keyMethods = "Mean gene-set z-score per sample, one-way ANOVA + BH, pairwise_tukeyhsd",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                Z = X.sub(X.mean(1), axis=0).div(X.std(1).replace(0, 1), axis=0)
                S = pd.DataFrame({k: Z.loc[v].mean() for k, v in sets.items()}).T
                r = pairwise_tukeyhsd(S.loc[k].values, g.values)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 18,
            fileName = "18_meta_analysis.py",
            title = "18 · DerSimonian-Laird Random-Effects Meta-Analysis & Forest",
            category = OmicsScriptCategory.QC_15_24,
            summary = "Pools within-study effect sizes (β, SE) across cohorts using DerSimonian-Laird random effects (τ², I², Cochran Q, BH padj) and draws forest plots.",
            cliUsage = "python 18_meta_analysis.py effects.csv out [n_forest=3]",
            keyMethods = "Inverse-variance weights w=1/SE², Cochran Q, τ² = max(0,(Q-(k-1))/c), I²%, w* = 1/(SE²+τ²)",
            linkedLabMode = OmicsLabMode.STOUFFER_META_FOREST,
            pythonCode = """
                w = 1 / S ** 2; fe = (w * B).sum(1) / w.sum(1); Q = (w * (B.sub(fe, axis=0)) ** 2).sum(1)
                c = w.sum(1) - (w ** 2).sum(1) / w.sum(1); tau2 = ((Q - (k - 1)) / c).clip(lower=0)
                ws = 1 / (S ** 2 + tau2.values[:, None]); est = (ws * B).sum(1) / ws.sum(1)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 19,
            fileName = "19_sc_annotate_integrate.py",
            title = "19 · scRNA Harmony Integration & Marker-Score Annotation",
            category = OmicsScriptCategory.QC_15_24,
            summary = "Integrates single-cell batches with Harmony, ranks cluster markers via Wilcoxon, scores canonical marker sets, and assigns cell types.",
            cliUsage = "python 19_sc_annotate_integrate.py data.h5ad out markers.json [batch_key]",
            keyMethods = "Harmony PCA integration, Wilcoxon rank_genes_groups, sc.tl.score_genes cluster argmax",
            linkedLabMode = OmicsLabMode.DECONVOLUTION_PEAKS,
            pythonCode = """
                for k, v in M.items(): sc.tl.score_genes(ad, v, score_name="score_" + k, use_raw=True)
                S = ad.obs[[f"score_{k}" for k in M]].groupby(ad.obs["leiden"]).mean()
                ad.obs["cell_type"] = ad.obs["leiden"].map(S.idxmax(axis=1)).astype(str)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 20,
            fileName = "20_deconvolution.py",
            title = "20 · Bulk Cell-Type Deconvolution via Non-Negative Least Squares",
            category = OmicsScriptCategory.QC_15_24,
            summary = "Estimates relative cell-type fractions in linear bulk CPM/TPM profiles against a cell-type signature matrix via NNLS.",
            cliUsage = "python 20_deconvolution.py bulk_cpm.csv signature.csv out",
            keyMethods = "scipy.optimize.nnls(A, y), L1 normalization w / sum(w)",
            linkedLabMode = OmicsLabMode.DECONVOLUTION_PEAKS,
            pythonCode = """
                for c in B.columns:
                    w, _ = nnls(A, B.loc[gn, c].values)
                    F[c] = w / w.sum() if w.sum() > 0 else w
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 21,
            fileName = "21_qc_outliers.py",
            title = "21 · Count Matrix Sample QC & Robust MAD PCA Outlier Detector",
            category = OmicsScriptCategory.QC_15_24,
            summary = "Flags anomalous samples using library size, detected genes, median pairwise Pearson r, and robust median/MAD Z-scores (>3.5) on PC1–3.",
            cliUsage = "python 21_qc_outliers.py counts.csv meta.csv out",
            keyMethods = "MAD = median(|X - med|) * 1.4826, outlier flag: robust_z > 3.5 or low median_corr",
            linkedLabMode = OmicsLabMode.QC_POWER_DESIGN,
            pythonCode = """
                med = np.median(P, 0); mad = np.median(np.abs(P - med), 0) * 1.4826 + 1e-9
                qc["robust_z_max"] = np.abs((P - med) / mad).max(1)
                qc["outlier_flag"] = (qc.robust_z_max > 3.5) | (qc.median_corr < med_c - 3.5 * mad_c)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 22,
            fileName = "22_peak_annotation.py",
            title = "22 · ChIP/ATAC-seq Peak-to-Nearest-TSS Strand-Aware Annotator",
            category = OmicsScriptCategory.QC_15_24,
            summary = "Binary-searches nearest annotated TSS per chromosome, computes strand-signed distance, and bins into promoter (≤1kb) vs enhancer tiers.",
            cliUsage = "python 22_peak_annotation.py peaks.bed tss.tsv out",
            keyMethods = "np.searchsorted nearest TSS lookup, strand-signed distance, promoter/distal binning",
            linkedLabMode = OmicsLabMode.DECONVOLUTION_PEAKS,
            pythonCode = """
                i = np.clip(np.searchsorted(pos, sub.mid.values), 1, len(pos) - 1)
                d = sub.mid.values - pos[j]; d = np.where(strand == "-", -d, d)
                A["category"] = pd.cut(A.dist_to_tss.abs(), [-1, 1000, 5000, 50000, 1e12],
                                       labels=["<=1 kb (promoter)", "1-5 kb", "5-50 kb", ">50 kb"])
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 23,
            fileName = "23_power_samplesize.py",
            title = "23 · Two-Group Per-Gene Statistical Power & Sample Size Planner",
            category = OmicsScriptCategory.QC_15_24,
            summary = "Estimates median within-group log2 SD from pilot data and calculates required replicates/group for 80% power across log2FC and α.",
            cliUsage = "python 23_power_samplesize.py logexpr.csv meta.csv out",
            keyMethods = "Pooled within-group median SD, TTestIndPower solve_power(effect_size=fc/sd, power=0.8)",
            linkedLabMode = OmicsLabMode.QC_POWER_DESIGN,
            pythonCode = """
                sd = np.sqrt(((X.loc[:, g == lv[0]].var(axis=1) + X.loc[:, g == lv[1]].var(axis=1)) / 2)).median()
                for fc in (0.5, 0.75, 1.0, 1.5, 2.0):
                    for a in (0.05, 0.001):
                        n = pw.solve_power(effect_size=fc / sd, alpha=a, power=0.8)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 24,
            fileName = "24_gene_id_map.py",
            title = "24 · Offline Ensembl Version-Stripping Gene ID Mapper",
            category = OmicsScriptCategory.QC_15_24,
            summary = "Strips Ensembl version suffixes (.12), joins against a local BioMart/GENCODE TSV map, and collapses duplicate symbols by highest mean expression.",
            cliUsage = "python 24_gene_id_map.py matrix.csv map.tsv out.csv",
            keyMethods = "Regex .\\d+$ version stripping, highest-mean duplicate symbol deduplication",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                X.index = X.index.astype(str).str.replace(r"\.\d+$", "", regex=True)
                X = X.join(M.drop_duplicates("id").set_index("id")["symbol"], how="inner")
                X = X.sort_values("_m", ascending=False).drop_duplicates("symbol").set_index("symbol")
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 25,
            fileName = "25_plot_heatmap.py",
            title = "25 · Clustered Z-Score Heatmap with Multi-Track Annotations",
            category = OmicsScriptCategory.PLOTS_25_36,
            summary = "Selects top-N variable features, row z-scores, attaches condition/batch color bars, and renders average-linkage Euclidean dendrograms.",
            cliUsage = "python 25_plot_heatmap.py matrix.csv meta.csv out [top_n=60] [--zscore]",
            keyMethods = "Row z-score, average-linkage Euclidean hierarchical clustering, italic gene labels",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                X = X.loc[X.var(axis=1).nlargest(topn).index]
                X = X.sub(X.mean(1), axis=0).div(X.std(1).replace(0, 1), axis=0)
                cg = sns.clustermap(X, cmap="vlag", center=0, col_colors=cols, method="average", metric="euclidean")
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 26,
            fileName = "26_plot_expression.py",
            title = "26 · Per-Gene Box + Strip Expression Panels with Welch/ANOVA P",
            category = OmicsScriptCategory.PLOTS_25_36,
            summary = "Generates individual publication box+jittered-strip panels for target genes with exact Welch t-test or one-way ANOVA P-values.",
            cliUsage = "python 26_plot_expression.py logexpr.csv meta.csv out GENE1 GENE2 ...",
            keyMethods = "Welch t-test (2 groups) or one-way ANOVA (>2 groups), boxplot + stripplot overlay",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                p = stats.ttest_ind(arr[0], arr[1], equal_var=False).pvalue if len(lv) == 2 else stats.f_oneway(*arr).pvalue
                save_panel(fig, fig_dir, f"expr_{gene}", f"P={p:.3g}; points = samples.")
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 27,
            fileName = "27_plot_correlation.py",
            title = "27 · Sample Correlation Clustermap & Gene-Gene Regression CI",
            category = OmicsScriptCategory.PLOTS_25_36,
            summary = "Plots full sample correlation heatmap plus pairwise gene-gene scatter with OLS line, 95% CI band, Pearson r, and Spearman ρ.",
            cliUsage = "python 27_plot_correlation.py matrix.csv out [GENE_X GENE_Y]",
            keyMethods = "Parametric Pearson r + rank Spearman rho + 95% regression confidence band",
            linkedLabMode = OmicsLabMode.STOUFFER_META_FOREST,
            pythonCode = """
                r, p = stats.pearsonr(x, y); rho, p2 = stats.spearmanr(x, y)
                sns.regplot(x=x, y=y, ax=ax, ci=95, scatter_kws=dict(s=60, edgecolor="k"))
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 28,
            fileName = "28_plot_enrichment.py",
            title = "28 · Pathway Enrichment Dot Plot & NES Diverging Bar Chart",
            category = OmicsScriptCategory.PLOTS_25_36,
            summary = "Visualizes top enriched GO/KEGG/MSigDB terms with dot size scaled to gene count and viridis color mapped to −log10(padj).",
            cliUsage = "python 28_plot_enrichment.py enrich.csv out term_col score_col padj_col size_col [top=15]",
            keyMethods = "Min-max dot size scaling, -log10(padj) viridis colormap, diverging NES bars",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                d = d.dropna(subset=[sc_, pc]).sort_values(pc).head(top).sort_values(sc_)
                ax.scatter(d[sc_], lab, s=40 + 260 * norm_size, c=-np.log10(d[pc]), cmap="viridis")
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 29,
            fileName = "29_plot_upset.py",
            title = "29 · Pure-Matplotlib UpSet Intersection Matrix for 4+ Gene Lists",
            category = OmicsScriptCategory.PLOTS_25_36,
            summary = "Computes exclusive boolean membership tuples across 4 or more gene sets and plots top 25 intersection bars above a connected dot matrix.",
            cliUsage = "python 29_plot_upset.py out A.txt B.txt C.txt D.txt ...",
            keyMethods = "Exclusive n-tuple set partition, ranked intersection bar + dot-matrix layout",
            linkedLabMode = OmicsLabMode.STOUFFER_META_FOREST,
            pythonCode = """
                memb = {g: tuple(g in S[n] for n in names) for g in allg}
                cnt = pd.Series(list(memb.values())).value_counts().head(25)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 30,
            fileName = "30_plot_forest_lollipop.py",
            title = "30 · Publication Forest Plot (95% CI) & Lollipop Effect Chart",
            category = OmicsScriptCategory.PLOTS_25_36,
            summary = "Renders side-by-side forest error-bar panels (with automatic 0 or 1 null reference line) and diverging red/blue lollipop charts.",
            cliUsage = "python 30_plot_forest_lollipop.py table.csv out label_col effect_col lo_col hi_col",
            keyMethods = "Asymmetric CI errorbars [effect-lo, hi-effect], diverging stem lollipop plot",
            linkedLabMode = OmicsLabMode.STOUFFER_META_FOREST,
            pythonCode = """
                ax.errorbar(d[ec], y, xerr=[d[ec] - d[lo], d[hi] - d[ec]], fmt="s", c="k", capsize=3)
                ax.hlines(y, 0, d[ec], color="0.6")
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 31,
            fileName = "31_plot_manhattan_qq.py",
            title = "31 · Genome-Wide Manhattan Plot & QQ Genomic Inflation λGC",
            category = OmicsScriptCategory.PLOTS_25_36,
            summary = "Orders chromosomes numerically, plots cumulative genomic coordinates with 5×10⁻⁸ GWAS line, and computes QQ genomic inflation factor λGC.",
            cliUsage = "python 31_plot_manhattan_qq.py results.csv out chrom_col pos_col p_col",
            keyMethods = "Cumulative chromosome coordinate offset, λ_GC = median(χ²_isf(p,1)) / χ²_ppf(0.5,1)",
            linkedLabMode = OmicsLabMode.VARIANTS_MANHATTAN_QQ,
            pythonCode = """
                obs = np.sort(-np.log10(d[p_]).values)[::-1]
                exp = -np.log10((np.arange(1, len(obs) + 1) - .5) / len(obs))
                lam = np.median(stats.chi2.isf(d[p_], 1)) / stats.chi2.ppf(.5, 1)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 32,
            fileName = "32_plot_distributions.py",
            title = "32 · Per-Sample Normalization QC: Boxplots, KDE Density & ECDF",
            category = OmicsScriptCategory.PLOTS_25_36,
            summary = "Generates 3 complementary distributional diagnostics (sample boxplots, group-colored KDE density curves, and empirical CDFs) to verify normalization.",
            cliUsage = "python 32_plot_distributions.py logexpr.csv meta.csv out",
            keyMethods = "IQR alignment boxplot, Gaussian KDE density overlay, non-parametric ECDF",
            linkedLabMode = OmicsLabMode.QC_POWER_DESIGN,
            pythonCode = """
                [sns.kdeplot(X[c].dropna(), ax=ax, color=pal[g[c]], lw=1.2) for c in X.columns]
                [ax.plot(np.sort(X[c].dropna()), np.linspace(0, 1, X[c].notna().sum())) for c in X.columns]
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 33,
            fileName = "33_plot_network.py",
            title = "33 · PPI / Correlation Network with Greedy Modularity Communities",
            category = OmicsScriptCategory.PLOTS_25_36,
            summary = "Builds a NetworkX graph from STRING or correlation edge tables, detects greedy-modularity communities, sizes nodes by degree, and labels top 25 hubs.",
            cliUsage = "python 33_plot_network.py edges.tsv out src_col dst_col [score_col] [min_score=0]",
            keyMethods = "greedy_modularity_communities, spring_layout, degree-scaled hub labeling",
            linkedLabMode = OmicsLabMode.MOFA_SNF_MULTIOMICS,
            pythonCode = """
                G = nx.from_pandas_edgelist(d, a, b, edge_attr=sc_ if sc_ else None)
                comm = list(nx.community.greedy_modularity_communities(G))
                pos = nx.spring_layout(G, seed=0, k=1.5 / np.sqrt(max(1, len(G))))
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 34,
            fileName = "34_plot_volcano_labeled.py",
            title = "34 · Publication Labeled Volcano Plot with Collision-Avoiding Callouts",
            category = OmicsScriptCategory.PLOTS_25_36,
            summary = "Highlights significant up (red) and down (blue) DEGs and automatically staggers vertical callout positions for the top-N genes by padj.",
            cliUsage = "python 34_plot_volcano_labeled.py de.csv out [n_label=10]",
            keyMethods = "Collision-avoiding y-offset callout placement, italic gene annotations",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                up = (d.padj < .05) & (d.log2FoldChange > 1); dn = (d.padj < .05) & (d.log2FoldChange < -1)
                lab = d[up | dn].sort_values("padj").head(nl)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 35,
            fileName = "35_timecourse_clusters.py",
            title = "35 · Temporal / Dose-Response K-Means Z-Score Trajectory Clusters",
            category = OmicsScriptCategory.PLOTS_25_36,
            summary = "Computes group mean trajectories across ordered time/dose levels, row z-scores top 3000 variable genes, clusters via K-Means, and plots cluster centroids.",
            cliUsage = "python 35_timecourse_clusters.py logexpr.csv meta.csv out [k=6]",
            keyMethods = "Ordered condition mean profiles, row z-score normalization, K-Means trajectory clustering",
            linkedLabMode = OmicsLabMode.BULK_DE_VOLCANO,
            pythonCode = """
                M = pd.DataFrame({c: X.loc[:, meta.condition == c].mean(axis=1) for c in order})
                Z = M.sub(M.mean(1), axis=0).div(M.std(1).replace(0, 1), axis=0).dropna()
                lab = KMeans(k, n_init=10, random_state=0).fit_predict(Z.values)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 36,
            fileName = "36_plot_composition.py",
            title = "36 · Stacked Cell-Type / Taxa Composition & BH Kruskal Tests",
            category = OmicsScriptCategory.PLOTS_25_36,
            summary = "Normalizes count tables to simplex proportions, renders per-sample and per-group stacked bar charts, and tests each component with Kruskal-Wallis + BH.",
            cliUsage = "python 36_plot_composition.py counts.csv meta.csv out",
            keyMethods = "Simplex normalization P = C / C.sum(), per-type Kruskal-Wallis + BH FDR",
            linkedLabMode = OmicsLabMode.MICROBIOME_PERMANOVA,
            pythonCode = """
                P = C / C.sum()
                T = pd.DataFrame([(t, stats.kruskal(*[P.loc[t, g == l] for l in lv]).pvalue) for t in P.index],
                                 columns=["type", "p"]).set_index("type")
                T["padj"] = bh(T.p.values)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 37,
            fileName = "37_mofa_lite.py",
            title = "37 · MOFA-lite Joint Multi-Omics Factor Analysis (Block-Scaled SVD)",
            category = OmicsScriptCategory.MULTIOMICS_37_45,
            summary = "Extracts joint latent factors via SVD on concatenated unit-block-scaled omics layers, quantifies R²% variance explained per layer, and exports top loadings.",
            cliUsage = "python 37_mofa_lite.py out meta.csv layerA.csv layerB.csv ... [--k=5]",
            keyMethods = "Block-scaled SVD B = U s Vt, per-layer variance explained ||u_i u_i^T Z_k||² / ||Z_k||²",
            linkedLabMode = OmicsLabMode.MOFA_SNF_MULTIOMICS,
            pythonCode = """
                Z = {k: zblock(d) for k, d in L.items()}; B = pd.concat(Z.values(), axis=1, keys=Z.keys())
                U, s, Vt = np.linalg.svd(B.values, full_matrices=False); Uk = U[:, :K]
                R2 = pd.DataFrame({k: [(np.linalg.norm(np.outer(Uk[:, i], Uk[:, i]) @ z.values) ** 2) /
                                       (np.linalg.norm(z.values) ** 2) * 100 for i in range(K)] for k, z in Z.items()})
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 38,
            fileName = "38_diablo_lite.py",
            title = "38 · DIABLO-lite Supervised Multi-Block L1 Classifier & Nested ROC",
            category = OmicsScriptCategory.MULTIOMICS_37_45,
            summary = "Compares single-layer vs integrated multi-omics out-of-fold ROC AUC using nested L1-penalized LogisticRegressionCV and extracts sparse multi-layer biomarkers.",
            cliUsage = "python 38_diablo_lite.py out meta.csv layerA.csv layerB.csv ...",
            keyMethods = "Nested LogisticRegressionCV(penalty='l1', solver='liblinear'), per-block vs ALL OOF AUC",
            linkedLabMode = OmicsLabMode.MOFA_SNF_MULTIOMICS,
            pythonCode = """
                mk = lambda: make_pipeline(StandardScaler(), LogisticRegressionCV(penalty="l1", solver="liblinear", Cs=8, cv=3))
                for k in list(Z) + ["ALL"]:
                    for tr, te in cv.split(X, y):
                        m = mk().fit(X[tr][:, cols], y[tr]); s[te] += m.predict_proba(X[te][:, cols])[:, 1]
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 39,
            fileName = "39_snf_lite.py",
            title = "39 · Similarity Network Fusion (SNF-lite) & Spectral Clustering",
            category = OmicsScriptCategory.MULTIOMICS_37_45,
            summary = "Builds adaptive Gaussian sample affinity matrices per omics layer, fuses them via 20-step KNN message passing P_i = S_i × P_other × S_i^T, and selects k by silhouette.",
            cliUsage = "python 39_snf_lite.py out meta.csv layerA.csv layerB.csv ... [--k=3]",
            keyMethods = "Adaptive local-scale affinity W, KNN sparse kernel S, 20-step cross-diffusion SNF, SpectralClustering",
            linkedLabMode = OmicsLabMode.MOFA_SNF_MULTIOMICS,
            pythonCode = """
                P = [norm(affinity(zblock(d).values)) for d in L.values()]; S = [knn(p) for p in P]
                for _ in range(20):
                    P = [norm(S[i] @ (sum(P[j] for j in range(len(P)) if j != i) / (len(P) - 1)) @ S[i].T) for i in range(len(P))]
                F = sum(P) / len(P)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 40,
            fileName = "40_cross_omics_correlation.py",
            title = "40 · Fast Vectorized Cross-Omics Spearman Rank Correlation & BH",
            category = OmicsScriptCategory.MULTIOMICS_37_45,
            summary = "Computes all-pairs Spearman rank correlations between two omics layers (e.g. Methylation–RNA or Protein–RNA) via normalized rank matrix multiplication + BH FDR.",
            cliUsage = "python 40_cross_omics_correlation.py out layerA.csv layerB.csv [topvar=1000]",
            keyMethods = "Centered rank L2 normalization R = r_A @ r_B^T, exact t-distribution P, global BH FDR",
            linkedLabMode = OmicsLabMode.STOUFFER_META_FOREST,
            pythonCode = """
                rk = lambda d: d.rank(axis=1).sub(d.rank(axis=1).mean(1), axis=0); ra, rb = rk(A), rk(B)
                R = (ra.values / np.linalg.norm(ra.values, axis=1, keepdims=True)) @ (rb.values / np.linalg.norm(rb.values, axis=1, keepdims=True)).T
                t = R * np.sqrt((n - 2) / np.clip(1 - R ** 2, 1e-12, None)); P = 2 * stats.t.sf(np.abs(t), n - 2)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 41,
            fileName = "41_combine_evidence.py",
            title = "41 · Multi-Layer Signed Stouffer Z, Fisher χ² & Concordance",
            category = OmicsScriptCategory.MULTIOMICS_37_45,
            summary = "Combines gene-level P-values and effect signs across RNA, Protein, and Methylation layers using signed Stouffer Z, Fisher's method, and sign concordance.",
            cliUsage = "python 41_combine_evidence.py out rna.csv protein.csv meth.csv ...",
            keyMethods = "Signed z_i = sign(effect)*Φ⁻¹(1-p/2), Stouffer Z = Σz_i/√k, Fisher χ² = -2Σln(p_i)",
            linkedLabMode = OmicsLabMode.STOUFFER_META_FOREST,
            pythonCode = """
                Z[n] = np.sign(d.effect) * stats.norm.isf(d.p.clip(1e-300, 1) / 2)
                st = Z.sum(1) / np.sqrt(k)
                R["stouffer_p"] = 2 * stats.norm.sf(np.abs(st))
                R["direction_concordant"] = Z.apply(lambda r: len(set(np.sign(r.dropna()))) == 1, axis=1)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 42,
            fileName = "42_consensus_clustering.py",
            title = "42 · Multi-Omics Subsampled Consensus Clustering & Delta-Area CDF",
            category = OmicsScriptCategory.MULTIOMICS_37_45,
            summary = "Runs 100× 80%-subsample K-Means across k=2..kmax on block-scaled multi-omics matrices, computes co-association CDF areas, and selects optimal k by Δ-area.",
            cliUsage = "python 42_consensus_clustering.py out meta.csv layerA.csv layerB.csv ... [--kmax=6]",
            keyMethods = "100x 80% subsampling co-association matrix C_ij, empirical CDF trapezoidal area & Δ-area",
            linkedLabMode = OmicsLabMode.MOFA_SNF_MULTIOMICS,
            pythonCode = """
                for _ in range(100):
                    idx = rng.choice(n, int(.8 * n), replace=False)
                    lab = KMeans(k, n_init=3).fit_predict(X[idx])
                    co[np.ix_(idx, idx)] += (lab[:, None] == lab[None]); cn[np.ix_(idx, idx)] += 1
                C = co / np.maximum(cn, 1)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 43,
            fileName = "43_multiomics_overview.py",
            title = "43 · Multi-Omics Layer Missingness, Sample Overlap & Per-Layer PCA",
            category = OmicsScriptCategory.MULTIOMICS_37_45,
            summary = "Audits feature counts, missing%, zero%, and sample intersection combinations across all omics layers, then plots per-layer PCA.",
            cliUsage = "python 43_multiomics_overview.py out meta.csv layerA.csv layerB.csv ...",
            keyMethods = "Cross-layer sample presence boolean matrix, median row imputation, per-layer PCA",
            linkedLabMode = OmicsLabMode.MOFA_SNF_MULTIOMICS,
            pythonCode = """
                S = pd.DataFrame({k: [d.shape[0], d.shape[1], d.isna().mean().mean()*100, (d==0).mean().mean()*100]
                                  for k, d in L.items()}, index=["features", "samples", "missing_pct", "zero_pct"]).T
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 44,
            fileName = "44_multilayer_network.py",
            title = "44 · Bipartite Multilayer Omics Network from Cross-Layer Pairs",
            category = OmicsScriptCategory.MULTIOMICS_37_45,
            summary = "Visualizes top BH-significant cross-omics correlation pairs as a bipartite graph with nodes colored by omics layer and edges colored by correlation sign.",
            cliUsage = "python 44_multilayer_network.py out cross_pairs.csv [max_edges=150]",
            keyMethods = "Bipartite spring layout, degree-scaled hub sizing, signed correlation edge coloring",
            linkedLabMode = OmicsLabMode.STOUFFER_META_FOREST,
            pythonCode = """
                for _, r in d.iterrows():
                    G.add_node(r[la], layer=la); G.add_node(r[lb], layer=lb); G.add_edge(r[la], r[lb], rho=r.rho)
            """.trimIndent(),
        ),
        OmicsScriptSpec(
            number = 45,
            fileName = "45_factor_trait_association.py",
            title = "45 · Multi-Omics Factor / PC vs Clinical Trait Association Heatmap",
            category = OmicsScriptCategory.MULTIOMICS_37_45,
            summary = "Tests PC1–3 of every omics layer against clinical metadata traits (Spearman for continuous traits, Kruskal-Wallis for categorical) with global BH FDR.",
            cliUsage = "python 45_factor_trait_association.py out meta.csv layerA.csv layerB.csv ...",
            keyMethods = "Automatic continuous (Spearman) vs categorical (Kruskal-Wallis) dispatch + global BH −log10(padj) heatmap",
            linkedLabMode = OmicsLabMode.MOFA_SNF_MULTIOMICS,
            pythonCode = """
                for k, d in L.items():
                    P = PCA(3).fit_transform(zblock(d).values)
                    for i in range(3):
                        for t in meta.columns:
                            # Spearman for numeric (>5 unique), Kruskal-Wallis for categorical
            """.trimIndent(),
        ),
    )

    fun filterScripts(category: OmicsScriptCategory, query: String): List<OmicsScriptSpec> {
        val q = query.trim().lowercase()
        return SCRIPTS.filter { s ->
            val catMatch = category == OmicsScriptCategory.ALL || s.category == category
            val qMatch = q.isEmpty() ||
                s.fileName.lowercase().contains(q) ||
                s.title.lowercase().contains(q) ||
                s.summary.lowercase().contains(q) ||
                s.keyMethods.lowercase().contains(q)
            catMatch && qMatch
        }
    }

    fun findByNumberOrQuery(query: String): OmicsScriptSpec? {
        val q = query.trim()
        val num = q.filter { it.isDigit() }.toIntOrNull()
        if (num != null) {
            SCRIPTS.firstOrNull { it.number == num }?.let { return it }
        }
        return SCRIPTS.firstOrNull {
            it.fileName.contains(q, ignoreCase = true) ||
                it.title.contains(q, ignoreCase = true) ||
                it.linkedLabMode.id.contains(q, ignoreCase = true)
        }
    }
}
