import styles from "./MultiSelectForm.module.css";
import CreatableSelect from "react-select/creatable";
import {useState} from "react";
import {useI18n} from "../../../../i18n/index.js";

export default function MultiSelectForm({
                                            children,
                                            value,
                                            onChange,
                                            onCreateOption,
                                            placeholder="",
                                            initialOptions,
                                            noOptionsMessage,
                                            menuPosition,
}) {
    const {t} = useI18n();
    const [options, setOptions] = useState(initialOptions);

    const handleTagChange = (newValue) => {
        onChange(newValue);
    };

    const handleTagCreate = (inputValue) => {
        const newOption = { value: inputValue.toLowerCase(), label: inputValue };

        setOptions(prev => [...prev, newOption]);

        onCreateOption(inputValue);
    };

    return(
        <div className={styles.form}>
            <label>
                {children}
            </label>
            <CreatableSelect
                className={styles.field}
                classNamePrefix="custom-select"
                isMulti={true}
                isClearable={true}
                options={options}
                value={value}
                onChange={handleTagChange}
                onCreateOption={handleTagCreate}
                placeholder={placeholder}
                noOptionsMessage={noOptionsMessage}
                menuPosition={menuPosition}
                formatCreateLabel={(inputValue) => t("tags.create", {name: inputValue})}
            />
        </div>
    )
}
