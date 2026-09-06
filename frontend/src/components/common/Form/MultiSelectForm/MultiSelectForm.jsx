import styles from "./MultiSelectForm.module.css";
import CreatableSelect from "react-select/creatable";
import {useState} from "react";

export default function MultiSelectForm({
                                            children,
                                            value,
                                            onChange,
                                            onCreateOption,
                                            placeholder="",
                                            initialOptions,
                                            noOptionsMessage
}) {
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
                formatCreateLabel={(inputValue) => `「${inputValue}」を新規作成`}
            />
        </div>
    )
}
