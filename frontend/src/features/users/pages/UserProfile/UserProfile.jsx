import {useEffect, useState} from "react";
import {Link, useNavigate, useParams} from "react-router-dom";
import {getProfile} from "../../../../api/profileApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import FileInfo from "../../../../components/common/File/FileInfo/FileInfo.jsx";
import Avatar from "../../../../components/common/User/Avatar/Avatar.jsx";
import Page from "../../../../components/layouts/Page/Page.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {getLinkView} from "../../../../utils/profileLink.js";
import {getStatusView} from "../../../../utils/worldChange.js";
import styles from "./UserProfile.module.css";

export default function UserProfile() {
    const {username} = useParams();

    // key で別のユーザーへの遷移時に状態をリセットする
    return <UserProfileContent key={username} username={username}/>;
}

function UserProfileContent({username}) {
    const {t} = useI18n();
    const navigate = useNavigate();
    const [profile, setProfile] = useState(null);
    const [errorMessage, setErrorMessage] = useState(null);

    useEffect(() => {
        let ignore = false;

        getProfile(username)
            .then((data) => {
                if (!ignore) setProfile(data);
            })
            .catch((error) => {
                if (!ignore) setErrorMessage(getFriendlyErrorMessage(error));
            });

        return () => {
            ignore = true;
        };
    }, [username]);

    return (
        <Page
            title={profile?.displayName ?? t("profile.title")}
            heading={t("profile.title")}
            actions={profile?.own && (
                <Button variant="secondary" onClick={() => navigate("/settings")}>
                    <i className="bi bi-pencil"></i> {t("profile.edit")}
                </Button>
            )}
        >
            {profile ? (
                <div className={styles.layout}>
                    <Summary profile={profile}/>
                    <Files profile={profile}/>
                    <Changes changes={profile.changes}/>
                </div>
            ) : (
                <Card>
                    <p className={styles.empty} role={errorMessage ? "alert" : "status"}>
                        {errorMessage ?? t("common.loading")}
                    </p>
                </Card>
            )}
        </Page>
    );
}

function Summary({profile}) {
    const {t, locale} = useI18n();
    const {stats} = profile;

    const statItems = [
        [t("profile.publicFiles"), stats.publicFiles],
        [t("profile.mergedChanges"), stats.mergedChanges],
        [t("profile.changedBlocks"), stats.changedBlocks],
    ];

    return (
        <Card className={styles.summary}>
            <div className={styles.header}>
                <Avatar url={profile.avatarUrl} className={styles.avatar}>
                    {profile.displayName.charAt(0).toUpperCase()}
                </Avatar>
                <div className={styles.identity}>
                    <div className={styles.nameRow}>
                        <h2 className={styles.name}>{profile.displayName}</h2>
                        <Badge variant="neutral">{profile.role}</Badge>
                    </div>
                    <p className={styles.sub}>{profile.address}</p>
                    {profile.createdAt && (
                        <p className={styles.sub}>
                            {t("profile.joined", {
                                date: new Date(profile.createdAt).toLocaleDateString(locale, {dateStyle: "medium"}),
                            })}
                        </p>
                    )}
                </div>
            </div>

            {profile.bio && <p className={styles.bio}>{profile.bio}</p>}

            {(profile.minecraftName || profile.email || profile.links.length > 0) && (
                <dl className={styles.details}>
                    {profile.minecraftName && (
                        <div>
                            <dt>{t("profile.minecraftName")}</dt>
                            <dd>{profile.minecraftName}</dd>
                        </div>
                    )}
                    {profile.email && (
                        <div>
                            <dt>{t("profile.email")}</dt>
                            <dd>
                                {profile.email}{" "}
                                {!profile.emailPublic && <Badge variant="neutral">{t("profile.emailPrivate")}</Badge>}
                            </dd>
                        </div>
                    )}
                    {profile.links.length > 0 && (
                        <div>
                            <dt>{t("profile.links")}</dt>
                            <dd className={styles.links}>
                                {profile.links.map((link) => {
                                    const {icon, label} = getLinkView(link);

                                    return (
                                        <a key={link} href={link} target="_blank" rel="noopener noreferrer nofollow">
                                            <i className={`bi ${icon}`} aria-hidden="true"></i> {label}
                                        </a>
                                    );
                                })}
                            </dd>
                        </div>
                    )}
                </dl>
            )}

            <dl className={styles.stats}>
                {statItems.map(([label, value]) => (
                    <div key={label}>
                        <dt>{label}</dt>
                        <dd>{value.toLocaleString(locale)}</dd>
                    </div>
                ))}
            </dl>
        </Card>
    );
}

function Files({profile}) {
    const {t, locale} = useI18n();
    const navigate = useNavigate();

    return (
        <Card
            title={t("profile.files")}
            padded={false}
            actions={profile.files.length > 0 && (
                <Button
                    variant="ghost"
                    size="sm"
                    onClick={() => navigate(`/files?uploader=${encodeURIComponent(profile.username)}`)}
                >
                    {t("common.viewAll")}
                </Button>
            )}
        >
            {profile.files.length === 0 ? <p className={styles.empty}>{t("profile.noFiles")}</p> : (
                <ul className={styles.list}>
                    {profile.files.map((file) => (
                        <li key={file.id}>
                            <Link to={`/files/${file.id}`} className={styles.fileLink}><FileInfo file={file}/></Link>
                            {!file.isPublic && <Badge variant="neutral">{t("files.field.private")}</Badge>}
                            <span className={styles.date}>{new Date(file.uploadedAt).toLocaleDateString(locale)}</span>
                        </li>
                    ))}
                </ul>
            )}
        </Card>
    );
}

function Changes({changes}) {
    const {t, locale} = useI18n();

    return (
        <Card title={t("profile.changes")} padded={false}>
            {changes.length === 0 ? <p className={styles.empty}>{t("profile.noChanges")}</p> : (
                <ul className={styles.list}>
                    {changes.map((change) => {
                        const view = getStatusView(change);

                        return (
                            <li key={change.id}>
                                <div className={styles.change}>
                                    <span className={styles.changeTitle}>{change.title}</span>
                                    <span className={styles.sub}>{t(`changes.dimensions.${change.dimension}`)}</span>
                                </div>
                                <Badge variant={view.variant}>{t(view.labelKey)}</Badge>
                                <span className={styles.date}>{new Date(change.createdAt).toLocaleDateString(locale)}</span>
                            </li>
                        );
                    })}
                </ul>
            )}
        </Card>
    );
}
