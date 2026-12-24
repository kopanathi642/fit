"""Lets Google's body model watch filmed exercises and saves what it sees. The unit tests in CameraTest.kt use the result.

1. film_people.py films the 3D person (or put your own video frames in a folder as 0000.jpg, 0001.jpg ... at 10 pictures a second)
2. pip install mediapipe==0.10.21 opencv-python   (this version brings the body model with it)
3. python3 record_tracker.py <folder with one folder per film> <tracker.json.gz>
Folder names look like squat__1.45__full: exercise, camera angle, and full, half, hard, other or person.
"""
import glob, gzip, json, os, sys
import cv2, mediapipe as mp

POINTS = [0, 7, 8, 11, 12, 13, 14, 15, 16, 23, 24, 25, 26, 27, 28, 31, 32]


def watch(folder, fps=10):
    frames, aspect = [], .75
    with mp.solutions.pose.Pose(model_complexity=1, min_detection_confidence=.55, min_tracking_confidence=.55) as pose:
        for i, file in enumerate(sorted(glob.glob(folder + '/*.jpg'))):
            picture = cv2.imread(file); aspect = picture.shape[1] / picture.shape[0]
            seen = pose.process(cv2.cvtColor(picture, cv2.COLOR_BGR2RGB)); points = None
            if seen.pose_landmarks:
                flat, deep = seen.pose_landmarks.landmark, seen.pose_world_landmarks.landmark
                points = [[round(flat[k].x, 3), round(flat[k].y, 3), round(flat[k].visibility, 2), round(deep[k].x, 2), round(deep[k].y, 2), round(deep[k].z, 2)] for k in POINTS]
            frames.append([round(i * 1000 / fps), points])
    return frames, round(aspect, 4)


films = []
for folder in sorted(glob.glob(sys.argv[1] + '/*/')):
    name = os.path.basename(folder.rstrip('/')); info = json.load(open(folder + 'done')); frames, aspect = watch(folder)
    films.append(dict(id=info['move'], name=name, kind=name.split('__')[-1], reps=info['reps'], limit=info.get('limit', 1.0), aspect=aspect, frames=frames)); print(name, len(frames), 'pictures')
gzip.GzipFile(sys.argv[2], 'wb', 9, mtime=0).write(json.dumps(dict(points=POINTS, films=films), separators=(',', ':')).encode())
