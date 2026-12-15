import {useEffect, useRef, useState} from "react";
import {fetchMap, getMapTileUrl} from "../../../../api/changeApi.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {CHUNK_SIZE, REGION_SIZE, toChunkRange} from "../../../../utils/worldChange.js";
import {getWorldErrorMessage} from "../../../../utils/worldErrors.js";
import styles from "./MapPicker.module.css";

const MIN_SCALE = 1 / 8;
const MAX_SCALE = 8;
const ZOOM_STEP = 1.5;
// 画像はサーバーが 1 枚ずつ作る。多く頼むと、状態の取得など他の通信が待たされる
const MAX_LOADING = 2;

const clampScale = (scale) => Math.min(MAX_SCALE, Math.max(MIN_SCALE, scale));

/** 最初に見せる場所。スポーン地点が無ければ、地形がある範囲の中央にする */
function getInitialView({tiles, spawn}) {
    if (spawn) return {x: spawn.x, z: spawn.z, scale: 1};
    if (tiles.length === 0) return {x: 0, z: 0, scale: 1};

    const middle = (values) => (Math.min(...values) + Math.max(...values) + 1) / 2 * REGION_SIZE;
    return {x: middle(tiles.map(({x}) => x)), z: middle(tiles.map(({z}) => z)), scale: 1};
}

function drawRange(context, toScreen, range, {fill, stroke, dash = []}) {
    const [left, top] = toScreen(range.minX, range.minZ);
    const [right, bottom] = toScreen(range.maxX + 1, range.maxZ + 1);

    context.fillStyle = fill;
    context.fillRect(left, top, right - left, bottom - top);

    // どんな色の地形の上でも見えるよう、白で縁取る
    context.strokeStyle = "#ffffff";
    context.lineWidth = 4;
    context.strokeRect(left, top, right - left, bottom - top);
    context.strokeStyle = stroke;
    context.lineWidth = 2;
    context.setLineDash(dash);
    context.strokeRect(left, top, right - left, bottom - top);
    context.setLineDash([]);
    return [left, top];
}

/**
 * 真上から見た地図で範囲を選ぶ。
 * - selection: 選択中の範囲（チャンク単位、両端を含むブロック座標）。未選択は null
 * - reservations: 同じディメンションで予約中の範囲
 */
export default function MapPicker({dimension, selection, reservations, onSelect}) {
    const {t} = useI18n();
    const {showError} = useError();
    const canvasRef = useRef(null);
    const dragRef = useRef(null);
    const [map, setMap] = useState(null);
    const [view, setView] = useState(null); // {x, z, scale}。x と z は画面中央のブロック座標
    const [size, setSize] = useState({width: 0, height: 0});
    const [images, setImages] = useState({}); // タイルの番号 → Image。読み込み中は "loading"、失敗は "failed"
    const [mode, setMode] = useState("select"); // select / move
    const [pointer, setPointer] = useState(null);

    useEffect(() => {
        let ignore = false;

        fetchMap(dimension).then((data) => {
            if (ignore) return;
            setMap(data);
            setView(getInitialView(data));
        }).catch((error) => {
            if (!ignore) showError(getWorldErrorMessage(error));
        });

        return () => {
            ignore = true;
        };
    }, [dimension, showError]);

    useEffect(() => {
        const observer = new ResizeObserver(([{contentRect}]) =>
            setSize({width: contentRect.width, height: contentRect.height}));
        observer.observe(canvasRef.current);
        return () => observer.disconnect();
    }, []);

    // 見えている範囲のタイルを、中央に近いものから読み込む
    useEffect(() => {
        if (!map || !view || Object.values(images).filter((image) => image === "loading").length >= MAX_LOADING) return;

        const distance = ({x, z}) => Math.max(
            Math.abs((x + 0.5) * REGION_SIZE - view.x) - size.width / view.scale / 2,
            Math.abs((z + 0.5) * REGION_SIZE - view.z) - size.height / view.scale / 2,
        );
        const next = map.tiles.map((tile, index) => ({tile, index, distance: distance(tile)}))
            .filter(({index, distance}) => !images[index] && distance < REGION_SIZE / 2)
            .sort((a, b) => a.distance - b.distance)[0];
        if (!next) return;

        const setImage = (value) => setImages((current) => ({...current, [next.index]: value}));
        const image = new Image();
        image.onload = () => setImage(image);
        image.onerror = () => setImage("failed");
        image.src = getMapTileUrl(dimension, next.tile);
        setImage("loading");
    }, [dimension, images, map, size, view]);

    useEffect(() => {
        const canvas = canvasRef.current;
        const ratio = window.devicePixelRatio || 1;
        canvas.width = Math.round(size.width * ratio);
        canvas.height = Math.round(size.height * ratio);
        if (!view) return;

        const context = canvas.getContext("2d");
        const toScreen = (x, z) => [
            (x - view.x) * view.scale + size.width / 2,
            (z - view.z) * view.scale + size.height / 2,
        ];
        context.scale(ratio, ratio);
        context.imageSmoothingEnabled = view.scale < 1;

        map.tiles.forEach((tile, index) => {
            if (!(images[index] instanceof Image)) return;
            const [left, top] = toScreen(tile.x * REGION_SIZE, tile.z * REGION_SIZE);
            const length = REGION_SIZE * view.scale;
            context.drawImage(images[index], left, top, length, length);
        });

        if (view.scale >= 1.5) {
            drawGrid(context, view, size, toScreen);
        }

        context.font = "600 12px sans-serif";
        for (const reservation of reservations) {
            const [left, top] = drawRange(context, toScreen, reservation, {
                fill: "rgba(220, 38, 38, 0.3)",
                stroke: "#dc2626",
            });
            context.lineWidth = 3;
            context.strokeStyle = "#ffffff";
            context.strokeText(reservation.title, left + 6, top + 16);
            context.fillStyle = "#991b1b";
            context.fillText(reservation.title, left + 6, top + 16);
        }
        if (selection) {
            drawRange(context, toScreen, selection, {
                fill: "rgba(37, 99, 235, 0.3)",
                stroke: "#2563eb",
                dash: [6, 4],
            });
        }
    }, [images, map, reservations, selection, size, view]);

    /** scale を変えても、point（画面上の位置）の下にあるブロックが動かないようにする */
    const zoom = (factor, point = {x: size.width / 2, y: size.height / 2}) => setView((current) => {
        if (!current) return current;
        const scale = clampScale(current.scale * factor);
        const shift = 1 / current.scale - 1 / scale;
        return {
            x: current.x + (point.x - size.width / 2) * shift,
            z: current.z + (point.y - size.height / 2) * shift,
            scale,
        };
    });

    // React の onWheel ではページのスクロールを止められないため、直接登録する
    const zoomRef = useRef(zoom);
    useEffect(() => {
        zoomRef.current = zoom;
    });
    useEffect(() => {
        const canvas = canvasRef.current;
        const handleWheel = (event) => {
            event.preventDefault();
            zoomRef.current(event.deltaY < 0 ? 1.2 : 1 / 1.2, {x: event.offsetX, y: event.offsetY});
        };
        canvas.addEventListener("wheel", handleWheel, {passive: false});
        return () => canvas.removeEventListener("wheel", handleWheel);
    }, []);

    const toBlock = ({nativeEvent: {offsetX, offsetY}}) => ({
        x: Math.floor((offsetX - size.width / 2) / view.scale + view.x),
        z: Math.floor((offsetY - size.height / 2) / view.scale + view.z),
    });

    const selectTo = (block) => onSelect(toChunkRange({
        x1: dragRef.current.block.x, z1: dragRef.current.block.z, x2: block.x, z2: block.z,
    }));

    const handlePointerDown = (event) => {
        // 2 本目の指では、操作をやり直さない
        if (!view || dragRef.current || event.button > 1) return;
        event.currentTarget.setPointerCapture(event.pointerId);

        const isMoving = mode === "move" || event.button === 1;
        dragRef.current = {
            id: event.pointerId, isMoving, view, block: toBlock(event), x: event.clientX, y: event.clientY,
        };
        if (!isMoving) selectTo(toBlock(event));
    };

    const handlePointerMove = (event) => {
        if (!view) return;
        const drag = dragRef.current;
        setPointer(toBlock(event));
        if (drag?.id !== event.pointerId) return;

        if (drag.isMoving) {
            setView({
                ...view,
                x: drag.view.x - (event.clientX - drag.x) / view.scale,
                z: drag.view.z - (event.clientY - drag.y) / view.scale,
            });
        } else {
            selectTo(toBlock(event));
        }
    };

    const handlePointerEnd = (event) => {
        if (dragRef.current?.id === event.pointerId) dragRef.current = null;
    };

    const isLoading = !map || Object.values(images).includes("loading");
    const hasFailed = Object.values(images).includes("failed");

    const renderMode = (value, icon) => (
        <Button
            variant={mode === value ? "primary" : "secondary"}
            size="sm"
            aria-pressed={mode === value}
            onClick={() => setMode(value)}
        >
            <i className={`bi ${icon}`}></i>
            {t(`changes.map.${value}`)}
        </Button>
    );

    return (
        <div className={styles.picker}>
            <div className={styles.toolbar}>
                {renderMode("select", "bi-bounding-box")}
                {renderMode("move", "bi-arrows-move")}
                <div className={styles.zoom}>
                    <Button variant="secondary" size="sm" aria-label={t("changes.map.zoomOut")} onClick={() => zoom(1 / ZOOM_STEP)}>
                        <i className="bi bi-dash-lg"></i>
                    </Button>
                    <Button variant="secondary" size="sm" aria-label={t("changes.map.zoomIn")} onClick={() => zoom(ZOOM_STEP)}>
                        <i className="bi bi-plus-lg"></i>
                    </Button>
                </div>
            </div>
            <div className={styles.viewport}>
                <canvas
                    ref={canvasRef}
                    className={`${styles.canvas} ${mode === "move" ? styles.moving : ""}`}
                    aria-label={t("changes.map.label")}
                    onPointerDown={handlePointerDown}
                    onPointerMove={handlePointerMove}
                    onPointerUp={handlePointerEnd}
                    onPointerCancel={handlePointerEnd}
                    onPointerLeave={() => setPointer(null)}
                />
                {map?.tiles.length === 0 && <p className={styles.empty}>{t("changes.map.empty")}</p>}
            </div>
            <div className={styles.status}>
                <span>{pointer ? `X ${pointer.x} / Z ${pointer.z}` : t("changes.map.hint")}</span>
                <span role="status">
                    {isLoading ? t("changes.map.loading") : hasFailed && t("changes.map.failed")}
                </span>
            </div>
        </div>
    );
}

/** 予約の単位が分かるよう、チャンクの境界に線を引く */
function drawGrid(context, view, size, toScreen) {
    const firstLine = (center, length) =>
        Math.floor((center - length / view.scale / 2) / CHUNK_SIZE) * CHUNK_SIZE;

    context.strokeStyle = "rgba(0, 0, 0, 0.25)";
    context.lineWidth = 1;
    context.beginPath();
    for (let x = firstLine(view.x, size.width); toScreen(x, 0)[0] <= size.width; x += CHUNK_SIZE) {
        const [left] = toScreen(x, 0);
        context.moveTo(left, 0);
        context.lineTo(left, size.height);
    }
    for (let z = firstLine(view.z, size.height); toScreen(0, z)[1] <= size.height; z += CHUNK_SIZE) {
        const [, top] = toScreen(0, z);
        context.moveTo(0, top);
        context.lineTo(size.width, top);
    }
    context.stroke();
}
