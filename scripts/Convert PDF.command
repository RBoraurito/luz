#!/bin/zsh
set -eu
cd "${0:A:h}/.."
file=$(osascript -e 'POSIX path of (choose file with prompt "Choose a PDF for Luz" of type {"com.adobe.pdf"})')
swift scripts/pdf.swift "$file"
echo 'Find the text next to the PDF. In Luz, choose Ajustes → Añadir texto.'
