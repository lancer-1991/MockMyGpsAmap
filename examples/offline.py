"""Run the JDK-only subset of the Android build checks."""
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
src = root / "android-studio-project/Mock-my-GPS/src/main/java/com"
with tempfile.TemporaryDirectory() as out:
    files = [src / "locationlab/fixedpoint/MockEngine.java",
             src / "locationlab/fixedpoint/CoordinateSolver.java",
             src / "github/warren_bank/mock_location/ui/setup/SetupFlow.java",
             root / "tests/CoordinateSolverTest.java", root / "tests/SetupFlowTest.java"]
    subprocess.run(["javac", "-encoding", "UTF-8", "--release", "8", "-d", out,
                    *files], check=True)
    for name in ("com.locationlab.fixedpoint.CoordinateSolverTest", "SetupFlowTest"):
        subprocess.run(["java", "-ea", "-cp", out, name], check=True)
