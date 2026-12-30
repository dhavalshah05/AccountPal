import os
import socket
import sys

command = os.environ.get("SSH_ORIGINAL_COMMAND")
if command == "check":
    print("AccountPal deployment login ready.")
    sys.exit(0)
if command != "deploy":
    sys.exit("Only check and deploy are available.")

with socket.socket(socket.AF_UNIX) as client:
    client.settimeout(360)
    client.connect("/run/accountpal-deploy.sock")
    with client.makefile() as stream:
        result = stream.readline().strip()
if not result.startswith("OK "):
    sys.exit(result or "Deployment failed. Check the AccountPal deployment service log.")
print(result)
