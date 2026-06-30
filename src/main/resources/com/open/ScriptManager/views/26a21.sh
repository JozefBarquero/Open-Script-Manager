#!/bin/bash

# Ir al directorio donde está el script
cd "$(dirname "$0")" || exit 1

for file in *.fxml; do
    [ -f "$file" ] || continue
    sed -i 's|xmlns="http://javafx.com/javafx/26"|xmlns="http://javafx.com/javafx/21"|g' "$file"
    echo "Modificado: $file"
done

echo "Listo."
