package com.geonavalta.appshare;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;

public final class ShareProvider extends ContentProvider {
    static Uri uri(Context context,File f){
        return new Uri.Builder().scheme("content").authority(context.getPackageName()+".files")
            .appendPath(f.getParentFile().getName()).appendPath(f.getName()).build();
    }
    private File resolve(Uri uri)throws FileNotFoundException{
        try{
            List<String> p=uri.getPathSegments();
            if(p.size()!=2||!p.get(0).matches("[0-9a-f-]{36}")||!p.get(1).equals(FilesUtil.safe(p.get(1))))
                throw new FileNotFoundException("Invalid URI");
            File root=AppArchive.vault(getContext()).getCanonicalFile();
            File f=new File(new File(root,p.get(0)),p.get(1)).getCanonicalFile();
            if(!f.getPath().startsWith(root.getPath()+File.separator)||!f.isFile())throw new FileNotFoundException();
            if(!FilesUtil.artifact(f.getName())&&!f.getName().equals("AppShare_bundle.zip"))throw new FileNotFoundException();
            return f;
        }catch(IOException e){throw new FileNotFoundException(e.getMessage());}
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){
        try{return resolve(uri).getName().endsWith(".apk")?"application/vnd.android.package-archive":"application/zip";}
        catch(Exception e){return "application/octet-stream";}
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!mode.equals("r"))throw new FileNotFoundException("Read only");
        return ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
        String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor c=new MatrixCursor(cols);
        try {File f=resolve(uri);Object[] values=new Object[cols.length];
            for(int i=0;i<cols.length;i++){
                if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))values[i]=f.getName();
                else if(OpenableColumns.SIZE.equals(cols[i]))values[i]=f.length();
            }
            c.addRow(values);
        }catch(Exception ignored){}
        return c;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
