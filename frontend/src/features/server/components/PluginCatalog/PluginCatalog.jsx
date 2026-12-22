import {useCallback, useEffect, useState} from "react";
import {fetchCatalogVersions, fetchInstallPlan, installFromCatalog, searchCatalog} from "../../../../api/pluginApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button, LinkButton} from "../../../../components/common/Buttons/Buttons.jsx";
import FilterBar from "../../../../components/common/Form/FilterBar/FilterBar.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatBytes} from "../../../../utils/fileManager.js";
import {getWorldErrorMessage} from "../../../../utils/worldErrors.js";
import styles from "./PluginCatalog.module.css";

const TYPE_VARIANT = {release: "success", beta: "warning", alpha: "danger"};

const projectUrl = (project) => `https://modrinth.com/plugin/${encodeURIComponent(project.slug ?? project.id)}`;

/**
 * Modrinth でプラグインを探して入れる。探す → バージョンを選ぶ → 依存を確かめて入れる、の順に進む。
 * 入れられるのは canInstall のとき（Admin）だけ。それ以外は確かめるところまで。
 * initialVersion を渡すと、そのバージョンの確認から始める（更新するとき）。戻ると閉じる
 */
export default function PluginCatalog({isOpen, onClose, canInstall, isBusy, onInstalled, initialVersion = null}) {
    const {t} = useI18n();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [project, setProject] = useState(null); // バージョンを選んでいるプロジェクト
    const [version, setVersion] = useState(initialVersion); // 入れる前に確かめているバージョン

    // 閉じたら最初の画面に戻す
    const handleClose = useCallback(() => {
        setProject(null);
        setVersion(null);
        onClose();
    }, [onClose]);
    // PlanStep の読み込みが毎回やり直されないよう、同じ関数を渡し続ける
    const backToVersions = useCallback(() => setVersion(null), []);

    const handleInstall = async (versionIds, name) => {
        try {
            await installFromCatalog(versionIds);
            showSuccess(t("pluginCatalog.installed", {name}));
            onInstalled();
            handleClose();
        } catch (error) {
            showError(getWorldErrorMessage(error));
        }
    };

    const renderStep = () => {
        if (version) {
            return (
                <PlanStep
                    version={version}
                    canInstall={canInstall}
                    isBusy={isBusy}
                    onBack={initialVersion ? handleClose : backToVersions}
                    onInstall={handleInstall}
                />
            );
        }
        if (project) {
            return <VersionStep project={project} onBack={() => setProject(null)} onSelect={setVersion}/>;
        }
        return <SearchStep onSelect={setProject}/>;
    };

    return (
        <Modal title={t("pluginCatalog.title")} icon="bi-box-seam" isOpen={isOpen} onClose={handleClose} size="lg">
            {isOpen && renderStep()}
        </Modal>
    );
}

function SearchStep({onSelect}) {
    const {t, locale} = useI18n();
    const {showError} = useError();
    const [query, setQuery] = useState("");
    const [page, setPage] = useState(0);
    const [result, setResult] = useState(null);
    const [isFailed, setIsFailed] = useState(false);

    useEffect(() => {
        let ignore = false;

        async function load() {
            setIsFailed(false);
            try {
                const data = await searchCatalog(query, page);
                if (!ignore) setResult(data);
            } catch (error) {
                if (ignore) return;
                setIsFailed(true);
                showError(getWorldErrorMessage(error));
            }
        }

        load();

        return () => {
            ignore = true;
        };
    }, [query, page, showError]);

    const handleSearch = (value) => {
        setQuery(value);
        setPage(0);
    };

    const downloads = new Intl.NumberFormat(locale, {notation: "compact"});
    const lastPage = result ? Math.max(0, Math.min(Math.ceil(result.total / result.pageSize), 50) - 1) : 0;

    const renderResults = () => {
        if (isFailed) return <p className={styles.empty}>{t("pluginCatalog.unavailable")}</p>;
        if (!result) return <p className={styles.empty}>{t("common.loading")}</p>;
        if (result.hits.length === 0) return <p className={styles.empty}>{t("search.noResults")}</p>;

        return (
            <ul className={styles.list}>
                {result.hits.map((hit) => (
                    <li key={hit.id} className={styles.item}>
                        <Icon url={hit.iconUrl}/>
                        <div className={styles.main}>
                            <div className={styles.title}>
                                <span className={styles.name}>{hit.title}</span>
                                {hit.author && <span className={styles.meta}>{t("pluginCatalog.by", {author: hit.author})}</span>}
                            </div>
                            {hit.description && <p className={styles.description}>{hit.description}</p>}
                            <span className={styles.meta}>
                                <i className="bi bi-download"></i> {downloads.format(hit.downloads)}
                            </span>
                        </div>
                        <div className={styles.actions}>
                            <ExternalLink project={hit}/>
                            <Button size="sm" onClick={() => onSelect(hit)}>{t("pluginCatalog.chooseVersion")}</Button>
                        </div>
                    </li>
                ))}
            </ul>
        );
    };

    return (
        <div className={styles.step}>
            <FilterBar placeholder={t("pluginCatalog.searchPlaceholder")} onSearch={handleSearch}/>
            {result && (
                result.gameVersion
                    ? <p className={styles.note}>{t("pluginCatalog.filtered", {version: result.gameVersion})}</p>
                    : <p className={styles.warning}><i className="bi bi-exclamation-triangle"></i> {t("pluginCatalog.versionUnknown")}</p>
            )}
            {renderResults()}
            {result && lastPage > 0 && (
                <div className={styles.pager}>
                    <Button variant="secondary" size="sm" disabled={page === 0} onClick={() => setPage(page - 1)}
                            aria-label={t("pluginCatalog.previous")}>
                        <i className="bi bi-chevron-left"></i>
                    </Button>
                    <span className={styles.meta}>{page + 1} / {lastPage + 1}</span>
                    <Button variant="secondary" size="sm" disabled={page >= lastPage} onClick={() => setPage(page + 1)}
                            aria-label={t("pluginCatalog.next")}>
                        <i className="bi bi-chevron-right"></i>
                    </Button>
                </div>
            )}
        </div>
    );
}

function VersionStep({project, onBack, onSelect}) {
    const {t, locale} = useI18n();
    const {showError} = useError();
    const [versions, setVersions] = useState(null);
    const [showUnstable, setShowUnstable] = useState(false);

    useEffect(() => {
        let ignore = false;

        async function load() {
            try {
                const data = await fetchCatalogVersions(project.id);
                if (!ignore) setVersions(data);
            } catch (error) {
                if (ignore) return;
                setVersions([]);
                showError(getWorldErrorMessage(error));
            }
        }

        load();

        return () => {
            ignore = true;
        };
    }, [project.id, showError]);

    const shown = (versions ?? []).filter((version) => showUnstable || version.type === "release");
    const hiddenCount = (versions ?? []).length - shown.length;
    const date = new Intl.DateTimeFormat(locale, {dateStyle: "medium"});

    const renderVersions = () => {
        if (!versions) return <p className={styles.empty}>{t("common.loading")}</p>;
        if (versions.length === 0) return <p className={styles.empty}>{t("pluginCatalog.noVersions")}</p>;
        if (shown.length === 0) return <p className={styles.empty}>{t("pluginCatalog.onlyUnstable")}</p>;

        return (
            <ul className={styles.list}>
                {shown.map((version) => (
                    <li key={version.id} className={styles.item}>
                        <div className={styles.main}>
                            <div className={styles.title}>
                                <span className={styles.name}>{version.versionNumber}</span>
                                <Badge variant={TYPE_VARIANT[version.type] ?? "neutral"}>
                                    {TYPE_VARIANT[version.type] ? t(`pluginCatalog.types.${version.type}`) : version.type}
                                </Badge>
                            </div>
                            <span className={styles.meta}>
                                {version.fileName} ・ {formatBytes(version.size)}
                                {version.published && <> ・ {date.format(new Date(version.published))}</>}
                            </span>
                        </div>
                        <div className={styles.actions}>
                            <Button size="sm" onClick={() => onSelect(version)}>{t("pluginCatalog.select")}</Button>
                        </div>
                    </li>
                ))}
            </ul>
        );
    };

    return (
        <div className={styles.step}>
            <StepHeader title={project.title} onBack={onBack}>
                <ExternalLink project={project}/>
            </StepHeader>
            <label className={styles.checkbox}>
                <input type="checkbox" checked={showUnstable} onChange={(e) => setShowUnstable(e.target.checked)}/>
                {t("pluginCatalog.showUnstable")}
                {!showUnstable && hiddenCount > 0 && <span className={styles.meta}>({hiddenCount})</span>}
            </label>
            {renderVersions()}
        </div>
    );
}

function PlanStep({version, canInstall, isBusy, onBack, onInstall}) {
    const {t} = useI18n();
    const {showError} = useError();
    const [plan, setPlan] = useState(null);
    const [selected, setSelected] = useState([]); // 一緒に入れる依存のバージョン ID
    const [isInstalling, setIsInstalling] = useState(false);

    useEffect(() => {
        let ignore = false;

        async function load() {
            try {
                const data = await fetchInstallPlan(version.id);
                if (ignore) return;
                setPlan(data);
                // 入っていないものは、最初から一緒に入れる側にしておく
                setSelected(data.dependencies
                    .filter((dependency) => dependency.version && !dependency.installed)
                    .map((dependency) => dependency.version.id));
            } catch (error) {
                if (ignore) return;
                showError(getWorldErrorMessage(error));
                onBack();
            }
        }

        load();

        return () => {
            ignore = true;
        };
    }, [version.id, showError, onBack]);

    if (!plan) return <p className={styles.empty}>{t("common.loading")}</p>;

    const toggle = (id, isChecked) =>
        setSelected((ids) => isChecked ? [...ids, id] : ids.filter((other) => other !== id));

    // 入っておらず、一緒にも入れないもの。入れても動かない可能性がある
    const missing = plan.dependencies.filter((dependency) =>
        !dependency.installed && !(dependency.version && selected.includes(dependency.version.id)));

    const handleInstall = async () => {
        setIsInstalling(true);
        await onInstall([plan.version.id, ...selected], plan.project.title);
        setIsInstalling(false);
    };

    return (
        <div className={styles.step}>
            <StepHeader title={`${plan.project.title} ${plan.version.versionNumber}`} onBack={onBack}/>
            <p className={styles.meta}>{plan.version.fileName} ・ {formatBytes(plan.version.size)}</p>

            <h5 className={styles.heading}>{t("pluginCatalog.dependencies")}</h5>
            {plan.dependencies.length === 0 ? (
                <p className={styles.note}>{t("pluginCatalog.noDependencies")}</p>
            ) : (
                <ul className={styles.list}>
                    {plan.dependencies.map((dependency) => {
                        const id = dependency.version?.id;

                        return (
                            <li key={dependency.project.id} className={styles.item}>
                                <label className={styles.checkbox}>
                                    <input
                                        type="checkbox"
                                        checked={id !== undefined && selected.includes(id)}
                                        disabled={id === undefined}
                                        onChange={(e) => toggle(id, e.target.checked)}
                                    />
                                    <Icon url={dependency.project.iconUrl}/>
                                    <span className={styles.name}>{dependency.project.title}</span>
                                    {dependency.version && <span className={styles.meta}>{dependency.version.versionNumber}</span>}
                                </label>
                                <div className={styles.actions}>
                                    {dependency.installed && <Badge variant="success">{t("pluginCatalog.alreadyInstalled")}</Badge>}
                                    {!dependency.version && <Badge variant="danger">{t("pluginCatalog.noCompatible")}</Badge>}
                                    <ExternalLink project={dependency.project}/>
                                </div>
                            </li>
                        );
                    })}
                </ul>
            )}

            {missing.length > 0 && (
                <p className={styles.warning} role="alert">
                    <i className="bi bi-exclamation-triangle"></i>{" "}
                    {t("pluginCatalog.missingWarning", {names: missing.map(({project}) => project.title).join(", ")})}
                </p>
            )}
            <p className={styles.note}>{t("pluginCatalog.trustNote")}</p>

            <div className={styles.footer}>
                {!canInstall && <span className={styles.meta}>{t("pluginCatalog.adminOnly")}</span>}
                <Button onClick={handleInstall} disabled={!canInstall || isBusy || isInstalling}>
                    <i className="bi bi-download"></i>
                    {isInstalling
                        ? t("common.downloading")
                        : t("pluginCatalog.install", {count: 1 + selected.length})}
                </Button>
            </div>
        </div>
    );
}

function StepHeader({title, onBack, children}) {
    const {t} = useI18n();

    return (
        <div className={styles.stepHeader}>
            <Button variant="ghost" size="sm" onClick={onBack} aria-label={t("pluginCatalog.back")}>
                <i className="bi bi-arrow-left"></i>
            </Button>
            <span className={styles.name}>{title}</span>
            {children}
        </div>
    );
}

function Icon({url}) {
    if (!url) return <span className={styles.icon}><i className="bi bi-plug"></i></span>;
    // 利用者の情報を Modrinth へ送らないよう、リファラーを付けない
    return <img className={styles.icon} src={url} alt="" loading="lazy" referrerPolicy="no-referrer"/>;
}

function ExternalLink({project}) {
    const {t} = useI18n();

    return (
        <LinkButton
            variant="ghost"
            size="sm"
            href={projectUrl(project)}
            target="_blank"
            rel="noopener noreferrer"
            aria-label={t("pluginCatalog.openModrinth", {name: project.title})}
            title={t("pluginCatalog.openModrinth", {name: project.title})}
        >
            <i className="bi bi-box-arrow-up-right"></i>
        </LinkButton>
    );
}
