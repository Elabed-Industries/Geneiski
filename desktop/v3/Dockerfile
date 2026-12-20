FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 OPENBLAS_NUM_THREADS=1 OMP_NUM_THREADS=1
RUN pip install --no-cache-dir numpy==2.4.2 scipy==1.17.0
WORKDIR /app
COPY analysis.py worker.py inspect_table.py /app/
USER 65534:65534
ENTRYPOINT ["python","-I","/app/worker.py"]
