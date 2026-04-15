# Brailleify

This tool automates the submission and tracking of HTML to Braille (PEF) conversion jobs using a local DAISY Pipeline 2 instance API. 

It takes a standard HTML document, bundles it over to a DAISY Pipeline instance working on a local Docker container or direct service, and polls the processing sequence. Once the Braille conversion successfully completes, it provides a direct URL to the final output `.pef` file.

## Requirements

Before running the processor, ensure you have:
- **Python 3.x** installed.
- **DAISY Pipeline 2** running locally (by default, it expects the pipeline API to respond at `http://127.0.0.1:8484`).

If you are missing the Python packages (`requests`, `requests-toolbelt`, `lxml`), don't worry! The bash script automatically handles all dependencies and isolates them in a Python virtual environment.

## How It Works

1. **Virtual Environment Setup:** The `run.sh` wrapper checks for an existing virtual environment (`venv`). It creates one and installs all packages listed in `requirements.txt` quietly if one does not exist.
2. **Dynamic Packaging:** The script (`docker-post-pip.py`) creates a dynamic XML job request targeting `html-to-pef` and binds your local HTML file into a zipped multipart payload.
3. **Execution & Polling:** The system fires an HTTP POST to start the conversion process. It then continuously polls `http://127.0.0.1:8484/ws/jobs/{id}` every 2 seconds.
4. **Resolution:** Upon success, parsing logic scans the final results and echoes back the URL pointing to your newly created `.pef` braille file.

## Usage

You can run the script via the bash wrapper. Pass the name of your file (without the `.html` extension) as the first argument. Ensure the `.html` file is residing in the same directory.

```bash
./run.sh handout
```

If your DAISY Pipeline HTTP API operates on a different port, you can explicitly configure it by passing the port parameter as the second argument:

```bash
./run.sh handout 8787
```

### Example Output

```text
Creating virtual environment in venv...
...
Activating virtual environment...
Installing requirements...
Running script...
2026-04-15 10:30:00,000 - INFO - Extracted Job ID: 2721531a-81b9-44cf-8fca-03a459029e08
2026-04-15 10:30:02,000 - INFO - Job status: RUNNING
2026-04-15 10:30:04,000 - INFO - Job status: SUCCESS
2026-04-15 10:30:04,000 - INFO - Result link: http://127.0.0.1:8484/ws/jobs/2721531a-81b9-44cf.../handout.pef
2026-04-15 10:30:05,000 - INFO - Downloading result to handout.pef...
2026-04-15 10:30:05,000 - INFO - Download completed.
``` 
