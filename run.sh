#!/usr/bin/env bash

# Check if the filename argument is provided
if [ -z "$1" ]; then
    echo "Usage: ./run.sh <filename_without_extension> [port]"
    echo "Example: ./run.sh handout 8484"
    exit 1
fi

# Set up virtual environment
VENV_DIR="venv"

if [ ! -d "$VENV_DIR" ]; then
    echo "Creating virtual environment in $VENV_DIR..."
    python3 -m venv "$VENV_DIR"
fi

# Activate the virtual environment
echo "Activating virtual environment..."
source "$VENV_DIR/bin/activate"

# Install requirements if not already present
if [ -f "requirements.txt" ]; then
    echo "Installing requirements..."
    pip install -q -r requirements.txt
fi

# Execute the python script with the provided arguments
echo "Running script..."
python docker-post-pip.py "$@"

# Deactivate after running
deactivate
