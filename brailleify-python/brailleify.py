#running on docker
import zipfile
import requests
import subprocess
from requests_toolbelt.multipart.encoder import MultipartEncoder
from lxml import etree as ElementTree
import os, shutil
import tempfile
#from bs4 import BeautifulSoup
import shutil
import logging

logging.basicConfig(level=logging.INFO, format='%(asctime)s - %(levelname)s - %(message)s')
logger = logging.getLogger(__name__)




def create_temporary_copy(path):
    tmp = tempfile.NamedTemporaryFile(delete=True)
    shutil.copy2(path, tmp.name)
    return tmp.name

def create_temporary_copy2(path, file):
    temp_dir = tempfile.gettempdir()
    temp_path = os.path.join(temp_dir, file)
    shutil.copy2(path, temp_path)
    return temp_path


import sys

multipart_fields = {}

if len(sys.argv) < 2:
    logger.error("Usage: python docker-post-pip.py <filename_without_extension> [port]")
    sys.exit(1)

base_name = sys.argv[1]
port = sys.argv[2] if len(sys.argv) > 2 else "8484"
ff = f"{base_name}.html"
file = os.path.join(os.getcwd(), ff)

if not os.path.exists(file):
    logger.error(f"Error: File {file} does not exist.")
    sys.exit(1)


def get_status(url):
        status = ''
        response = requests.get(url)
        response = str(response.content, 'utf-8')
        xml = ElementTree.XML(response.split("?>")[-1])
        job_status = xml.attrib["status"]
        if job_status == "SUCCESS":
            status = "SUCCESS"
        elif job_status == "RUNNING":
            status = "Running"
        else:
            status = "Error"
        return status



job_docker3 = f"""
    <jobRequest xmlns='http://www.daisy.org/ns/pipeline/data'>
    <script href='http://localhost:{port}/ws/scripts/html-to-pef'/>
    <input name='source'>
        <!-- file @src is referring to a file inside a separate folder or archive -->
        <item value='{ff}'/>
    </input>
    <option name="transform">(formatter:dotify)(translator:liblouis)(dots:6)(grade:0)</option>
    <option name="page-width">38</option>
    <option name="page-height">29</option>
    <option name="toc-depth">2</option>
    <option name="maximum-number-of-sheets">50</option>
    <option name="include-production-notes">true</option>
    <option name="hyphenation">auto</option>
    <option name="allow-volume-break-inside-leaf-section-factor">10</option>
    <option name="prefer-volume-break-before-higher-level-factor">1</option>
    <option name="stylesheet-parameters">(skip-margin-top-of-page:true)</option>
    <option name="include-preview">true</option>
</jobRequest>"""


jobRequest_file_obj = tempfile.NamedTemporaryFile(suffix=".xml")
file_obj = tempfile.NamedTemporaryFile(suffix=".zip")
logger.debug(file_obj)
context_path = file_obj.name
logger.debug("context name")
logger.debug(context_path)

temp_path = create_temporary_copy(file)


temp = create_temporary_copy2(file, ff)

logger.debug("temp patj")
logger.debug(temp)

with zipfile.ZipFile(context_path, 'w') as archive:
    archive.write(str(temp), ff, compress_type=zipfile.ZIP_DEFLATED)


logger.debug('context_path')
logger.debug(context_path)
context_file = open(context_path, 'rb')
logger.debug(context_file)



jobRequest_path = jobRequest_file_obj.name
f = open(jobRequest_path, "a")
f.write(job_docker3)
f.close()


jobRequest_file = open(jobRequest_path, 'rb')





#context_file = open('zipfile.zip', 'rb')
multipart_fields["job-data"] = ('context.zip', context_file, 'application/zip')

multipart_fields["job-request"] = ('jobRequest.xml', jobRequest_file, 'application/xml')
multipart = MultipartEncoder(fields=multipart_fields)

logger.debug(multipart_fields)

import time

response = requests.post(f"http://127.0.0.1:{port}/ws/jobs", data=multipart, headers={"Content-Type": multipart.content_type})
logger.debug(str(response.content, 'utf-8'))

# Extract Job ID
ns = {'ns': 'http://www.daisy.org/ns/pipeline/data'}
try:
    xml_resp = ElementTree.fromstring(response.content)
    job_id = xml_resp.attrib.get("id")
except Exception as e:
    # fallback if XML parsing fails due to encoding declaration in string
    response_str = str(response.content, 'utf-8')
    xml_resp = ElementTree.XML(response_str.split("?>")[-1].encode('utf-8'))
    job_id = xml_resp.attrib.get("id")

if job_id:
    logger.info(f"Extracted Job ID: {job_id}")
    url = f"http://127.0.0.1:{port}/ws/jobs/{job_id}"
    
    while True:
        resp = requests.get(url)
        try:
            xml_status = ElementTree.fromstring(resp.content)
        except Exception:
            resp_str = str(resp.content, 'utf-8')
            xml_status = ElementTree.XML(resp_str.split("?>")[-1].encode('utf-8'))
            
        status = xml_status.attrib.get("status")
        logger.info(f"Job status: {status}")
        
        if status == "SUCCESS":
            results = xml_status.xpath(".//ns:result", namespaces=ns)
            expected_pef = ff.replace(".html", ".pef")
            for res in results:
                href = res.attrib.get("href")
                if href and href.endswith(expected_pef):
                    logger.info(f"Result link: {href}")
                    logger.info(f"Downloading result to {expected_pef}...")
                    res_content = requests.get(href)
                    if res_content.status_code == 200:
                        with open(os.path.join(os.getcwd(), expected_pef), 'wb') as pef_file:
                            pef_file.write(res_content.content)
                        logger.info("Download completed.")
                    else:
                        logger.error(f"Failed to download result, status code: {res_content.status_code}")
            break
        elif status in ["ERROR", "FAIL", "FAILED"]:
            logger.error("Job failed.")
            break
            
        time.sleep(2)
else:
    logger.error("Failed to extract job ID.")
