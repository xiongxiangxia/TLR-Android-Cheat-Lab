
.method private static attachTlrPreview(Landroid/widget/LinearLayout;Landroid/app/Activity;Ljava/lang/Object;)V
    .locals 6

    :try_start_tlr_bridge
    invoke-virtual {p1}, Landroid/app/Activity;->getClassLoader()Ljava/lang/ClassLoader;
    move-result-object v0

    const-string v1, "tlr.preview.ProficiencyPreview"
    const/4 v2, 0x1
    invoke-static {v1, v2, v0}, Ljava/lang/Class;->forName(Ljava/lang/String;ZLjava/lang/ClassLoader;)Ljava/lang/Class;
    move-result-object v0

    const/4 v3, 0x2
    new-array v1, v3, [Ljava/lang/Class;
    const-class v4, Landroid/widget/LinearLayout;
    const/4 v5, 0x0
    aput-object v4, v1, v5
    const-class v4, Ljava/lang/ClassLoader;
    aput-object v4, v1, v2

    const-string v4, "attach"
    invoke-virtual {v0, v4, v1}, Ljava/lang/Class;->getMethod(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;
    move-result-object v0

    new-array v1, v3, [Ljava/lang/Object;
    aput-object p0, v1, v5
    invoke-virtual {p2}, Ljava/lang/Object;->getClass()Ljava/lang/Class;
    move-result-object v3
    invoke-virtual {v3}, Ljava/lang/Class;->getClassLoader()Ljava/lang/ClassLoader;
    move-result-object v3
    aput-object v3, v1, v2
    const/4 v2, 0x0
    invoke-virtual {v0, v2, v1}, Ljava/lang/reflect/Method;->invoke(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;
    :try_end_tlr_bridge
    .catch Ljava/lang/ReflectiveOperationException; {:try_start_tlr_bridge .. :try_end_tlr_bridge} :failed_tlr_bridge
    .catch Ljava/lang/LinkageError; {:try_start_tlr_bridge .. :try_end_tlr_bridge} :failed_tlr_bridge
    return-void

    :failed_tlr_bridge
    move-exception v0
    const-string v1, "TLRPreview"
    const-string v2, "Could not attach page extensions"
    invoke-static {v1, v2, v0}, Landroid/util/Log;->e(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Throwable;)I
    return-void
.end method
.method private static setTlrEnglish()V
    .locals 3

    sget-object v0, Lcom/fiveplay/mod/RMS/internal/ModMenuRMS;->statusModMenuItem:Ljava/util/List;
    const/4 v1, 0x0
    invoke-interface {v0, v1}, Ljava/util/List;->get(I)Ljava/lang/Object;
    move-result-object v0
    check-cast v0, [Ljava/lang/Object;
    sget-object v2, Lcom/fiveplay/mod/RMS/internal/ModMenuRMS$Language;->English:Lcom/fiveplay/mod/RMS/internal/ModMenuRMS$Language;
    aput-object v2, v0, v1
    return-void
.end method
